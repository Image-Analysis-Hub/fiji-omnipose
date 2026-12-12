package fiji.plugin.trackmate.omnipose;

import java.io.IOException;

import org.apposed.appose.BuildException;
import org.apposed.appose.TaskException;
import org.scijava.Cancelable;
import org.scijava.ui.config.fiji.ApposeUtils;

import fiji.plugin.appose.omnipose.Omnipose;
import fiji.plugin.appose.omnipose.OmniposePlugin;
import fiji.plugin.appose.omnipose.OmniposeTrackMateConfig;
import fiji.plugin.trackmate.Logger;
import fiji.plugin.trackmate.Settings;
import fiji.plugin.trackmate.Spot;
import fiji.plugin.trackmate.SpotCollection;
import fiji.plugin.trackmate.TrackMate;
import fiji.plugin.trackmate.detection.LabelImageDetectorFactory;
import fiji.plugin.trackmate.detection.SpotGlobalDetector;
import fiji.plugin.trackmate.detection.ThresholdDetectorFactory;
import ij.ImagePlus;
import net.imagej.ImgPlus;
import net.imagej.axis.Axes;
import net.imagej.axis.AxisType;
import net.imglib2.FinalInterval;
import net.imglib2.Interval;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.algorithm.MultiThreaded;
import net.imglib2.appose.util.AxisInfo;
import net.imglib2.omnipose.OmniposeOutput;
import net.imglib2.omnipose.OmniposeParameters;
import net.imglib2.omnipose.OmniposeRunner;
import net.imglib2.omnipose.OmniposeRunnerWrapper;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.RealType;
import net.imglib2.type.numeric.integer.UnsignedShortType;
import net.imglib2.view.Views;

public class OmniposeDetector< T extends RealType< T > & NativeType< T > >
		implements SpotGlobalDetector< T >, Cancelable, MultiThreaded
{

	private final ImgPlus< T > img;

	private final Interval interval;

	private Logger logger = Logger.VOID_LOGGER;

	private final String baseErrorMessage;

	private String errorMessage;

	private long processingTime;

	private SpotCollection spots;

	private String cancelReason;

	private boolean isCanceled;

	private final OmniposeTrackMateConfig config;

	private int numThreads;

	private TrackMate cancelable = null;

	public OmniposeDetector(
			final ImgPlus< T > img,
			final Interval interval,
			final OmniposeTrackMateConfig config )
	{
		this.img = img;
		this.config = config;
		this.baseErrorMessage = "[Omnipose Detector] ";
		/*
		 * Preprocess the interval. TrackMate gives us an interval where the
		 * C-axis is missing. But we needs it.
		 */
		final int cAxis = img.dimensionIndex( Axes.CHANNEL );
		final long[] min = img.minAsLongArray();
		final long[] max = img.maxAsLongArray();
		for ( final AxisType axisType : Axes.knownTypes() )
		{
			final int index = img.dimensionIndex( axisType );
			if ( index < 0 )
				continue;
			if ( axisType.equals( Axes.CHANNEL ) )
			{
				min[ index ] = 0;
				max[ index ] = img.dimension( index ) - 1;
			}
			else
			{
				int id;
				if ( cAxis >= 0 && index >= cAxis )
					id = index - 1;
				else
					id = index;
				min[ index ] = interval.min( id );
				max[ index ] = interval.max( id );
			}
		}
		this.interval = new FinalInterval( min, max );
		setNumThreads();
	}

	@Override
	public boolean process()
	{
		final long start = System.currentTimeMillis();
		isCanceled = false;
		cancelReason = null;
		cancelable = null;

		// Convert config to Cellpose parameters.
		final OmniposeParameters params = OmniposePlugin.toParams( config );

		// The data we want to process.
		final RandomAccessibleInterval< T > input = Views.interval( img, interval );

		// Axis info (for one time point).
		final AxisInfo axisInfo = ApposeUtils.getAxisInfo( img );

		// Run Omnipose.
		final String torchVersion = config.torchVersion().getValue();
		final OmniposeOutput< UnsignedShortType > output;
		try
		{
			final UnsignedShortType outputType = new UnsignedShortType();
			final TrackMateApposeListener l = new TrackMateApposeListener( logger );
			final OmniposeRunner runner = OmniposeRunner.create( l, l, torchVersion );
			runner.init();
			if ( axisInfo.nTimePoints( input ) > 1 )
			{
				final OmniposeRunnerWrapper wrapper = new OmniposeRunnerWrapper(
						runner, d -> logger.setProgress( d ), () -> isCanceled() );
				output = wrapper.run( input, axisInfo, outputType, params );
			}
			else
			{
				runner.setInput( input, axisInfo, outputType );
				runner.run( params );
				output = runner.getOutput();
			}
		}
		catch ( final IOException e )
		{
			errorMessage = baseErrorMessage + "Failed to read the environment specification for Omnipose:\n"
					+ e.getMessage() + '\n';
			e.printStackTrace();
			return false;
		}
		catch ( final BuildException e )
		{
			errorMessage = baseErrorMessage + "Failed building the Omnipose environment:\n"
					+ e.getMessage() + '\n';
			e.printStackTrace();
			return false;
		}
		catch ( final InterruptedException e )
		{
			errorMessage = baseErrorMessage + "Omnipose was interrupted:\n"
					+ e.getMessage() + '\n';
			e.printStackTrace();
			return false;
		}
		catch ( final TaskException e )
		{
			errorMessage = baseErrorMessage + "Running Omnipose Python scripts failed:\n"
					+ e.getMessage() + '\n';
			e.printStackTrace();
			return false;
		}

		// Post-process the label output.

		// Configure a TrackMate that can run on the label output.
		final ImagePlus[] outputs = Omnipose.toImp( output );
		final ImagePlus labelsImp = outputs[ 0 ];
		ApposeUtils.copyCalibration( img, labelsImp );

		final Settings settings = new Settings( labelsImp );
		settings.detectorFactory = new LabelImageDetectorFactory<>();
		settings.detectorSettings = settings.detectorFactory.getDefaultSettings();
		settings.detectorSettings.put( ThresholdDetectorFactory.KEY_SIMPLIFY_CONTOURS, config.simplifyContours().getValue() );
		settings.detectorSettings.put( ThresholdDetectorFactory.KEY_SMOOTHING_SCALE, config.smoothingScale().getValue() );

		// Run it.
		final TrackMate trackmate = new TrackMate( settings );
		this.cancelable = trackmate;
		trackmate.setNumThreads( numThreads );
		trackmate.getModel().setLogger( logger );
		if ( !trackmate.execDetection() )
		{
			errorMessage = baseErrorMessage + "Failed to post-process the Omnipose output:\n"
					+ trackmate.getErrorMessage() + '\n';
			return false;
		}
		final SpotCollection lSpots = trackmate.getModel().getSpots();

		// Shift the spots to account for the interval we processed.
		final double[] origin = new double[ img.numDimensions() ];
		for ( int d = 0; d < img.numDimensions(); d++ )
			origin[ d ] = interval.min( d ) * img.averageScale( d );
		final int t0 = ( axisInfo.nTimePoints( input ) >= 0 ) ? ( int ) interval.min( axisInfo.t() ) : 0;
		for ( final Spot spot : lSpots.iterable( false ) )
		{
			spot.move( origin );
			spot.putFeature( Spot.FRAME,  spot.getFeature( Spot.FRAME )+ t0 );
		}
		this.spots = SpotCollection.fromCollection( lSpots.iterable( false ) );
		
		this.processingTime = System.currentTimeMillis() - start;
		cancelable = null;
		return true;
	}

	@Override
	public SpotCollection getResult()
	{
		return spots;
	}

	@Override
	public boolean checkInput()
	{
		if ( null == img )
		{
			errorMessage = baseErrorMessage + "Image is null.";
			return false;
		}
		return true;
	}

	@Override
	public String getErrorMessage()
	{
		return errorMessage;
	}

	@Override
	public long getProcessingTime()
	{
		return processingTime;
	}

	// --- SpotGlobalDetector methods ---

	@Override
	public void setLogger( final Logger logger )
	{
		this.logger = logger;
	}

	// --- org.scijava.Cancelable methods ---

	@Override
	public boolean isCanceled()
	{
		return isCanceled;
	}

	@Override
	public void cancel( final String reason )
	{
		isCanceled = true;
		cancelReason = reason;
		if ( cancelable != null )
			cancelable.cancel( reason );
	}

	@Override
	public String getCancelReason()
	{
		return cancelReason;
	}

	// --- Multithreaded methods ---

	@Override
	public void setNumThreads()
	{
		this.numThreads = Runtime.getRuntime().availableProcessors() / 2;
	}

	@Override
	public void setNumThreads( final int numThreads )
	{
		this.numThreads = numThreads;
	}

	@Override
	public int getNumThreads()
	{
		return numThreads;
	}
}
