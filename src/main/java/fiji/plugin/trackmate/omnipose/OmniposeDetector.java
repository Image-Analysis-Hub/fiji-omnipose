/*-
 * #%L
 * Running Omnipose with a Fiji plugin based on Appose.
 * %%
 * Copyright (C) 2026 Institut Pasteur
 * %%
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * 3. Neither the name of the My Company nor the names of its contributors
 *    may be used to endorse or promote products derived from this software without
 *    specific prior written permission.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING,
 * BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
 * LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE
 * OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED
 * OF THE POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */
package fiji.plugin.trackmate.omnipose;

import java.io.IOException;

import org.apposed.appose.BuildException;
import org.apposed.appose.TaskException;
import org.scijava.Cancelable;
import org.scijava.ui.config.fiji.ApposeUtils;

import fiji.plugin.appose.omnipose.OmniposePlugin;
import fiji.plugin.appose.omnipose.OmniposeTrackMateConfig;
import fiji.plugin.trackmate.Logger;
import fiji.plugin.trackmate.SpotCollection;
import fiji.plugin.trackmate.detection.DetectionUtils;
import fiji.plugin.trackmate.detection.SpotGlobalDetector;
import net.imagej.ImgPlus;
import net.imagej.axis.Axes;
import net.imagej.axis.AxisType;
import net.imglib2.FinalInterval;
import net.imglib2.Interval;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.algorithm.MultiThreaded;
import net.imglib2.appose.utils.AxisInfo;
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

	/**
	 * The interval as given by TrackMate, with the channel axis missing: this
	 * is the axis space of the label output of Omnipose.
	 */
	private final Interval intervalLabels;

	private Logger logger = Logger.VOID_LOGGER;

	private final String baseErrorMessage;

	private String errorMessage;

	private long processingTime;

	private SpotCollection spots;

	private String cancelReason;

	private boolean isCanceled;

	private final OmniposeTrackMateConfig config;

	private int numThreads;

	public OmniposeDetector(
			final ImgPlus< T > img,
			final Interval interval,
			final OmniposeTrackMateConfig config )
	{
		this.img = img;
		this.config = config;
		this.baseErrorMessage = "[Omnipose Detector] ";
		this.intervalLabels = interval;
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
						runner, logger::setProgress, this::isCanceled );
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

		if ( output == null )
		{
			// Canceled early.
			this.spots = new SpotCollection();
			this.processingTime = System.currentTimeMillis() - start;
			return true;
		}

		// Post-process the label output: detect spots on the labels.
		try
		{
			this.spots = DetectionUtils.fromLabels(
					ApposeUtils.toImgPlus( output.labels, output.axesLabels, img ),
					intervalLabels,
					config.simplifyContours().getValue(),
					config.smoothingScale().getValue(),
					numThreads,
					this::isCanceled, logger );
		}
		catch ( final IllegalStateException e )
		{
			errorMessage = baseErrorMessage + e.getMessage() + '\n';
			return false;
		}

		this.processingTime = System.currentTimeMillis() - start;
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
