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
package fiji.plugin.appose.omnipose;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.apposed.appose.TaskEvent;
import org.scijava.Cancelable;
import org.scijava.ui.config.fiji.ApposeUtils;
import org.scijava.ui.config.fiji.ConfigFijiPluginPreviewable;
import org.scijava.ui.config.fiji.listeners.ProgressApposeListener;
import org.scijava.ui.config.visitors.gui.FrameBuilder.ConfigFrame;

import ij.IJ;
import ij.ImagePlus;
import ij.gui.Roi;
import net.imagej.ImgPlus;
import net.imglib2.appose.utils.AxisInfo;
import net.imglib2.omnipose.OmniposeOutput;
import net.imglib2.omnipose.OmniposeParameters;
import net.imglib2.omnipose.OmniposeRunner;
import net.imglib2.omnipose.OmniposeRunnerWrapper;
import net.imglib2.type.numeric.integer.UnsignedShortType;

public class OmniposePlugin extends ConfigFijiPluginPreviewable< OmniposePluginConfig > implements Cancelable
{

	private OmniposeRunner runner;

	private String previousTorchVersion;

	private ProgressApposeListener listener;

	/**
	 * Whether a time series is being processed. While true, the per-frame
	 * messages of the Python script are suppressed: they would flash for less
	 * than a second between the wrapper's time-point messages, and the wrapper
	 * reports progress itself. Cold-start messages still get through.
	 */
	private final AtomicBoolean seriesRun = new AtomicBoolean( false );

	public static OmniposeParameters toParams( final OmniposeBaseConfig config )
	{
		final String selection = config.builtinOrCustom().getSelection().getKey();
		final boolean isBuiltin = selection.equals( "BUILTIN_MODEL" );

		final OmniposeParameters params = OmniposeParameters.builder()
				.model( isBuiltin ? config.builtinModel().getValue() : null )
				.customModel( isBuiltin ? null : config.customModel().getValue() )
				.diameter( config.diameter().getValue() )
				.channels( config.channel().getValue(), 0 )
				.minSize( config.minSize().getValue() )
				.normalize( config.normalize().getValue() )
				.resample( true ) // Must be true here, as we expect the output
									// to have the same size as the input.
				.maskThreshold( config.maskThreshold().getValue() )
				.flowThreshold( config.flowThreshold().getValue() )
				.tileOverlap( config.tileOverlap().getValue() )
				.computeFlows( ( config instanceof OmniposePluginConfig )
						? ( ( OmniposePluginConfig ) config ).exportFlows().getValue()
						: false )
				.do3D( config.do3D().getValue() )
				.stitchThreshold( config.stitchThreshold().getValue() )
				.nIter( config.nIter().getValue() )
				.torchVersion( config.torchVersion().getValue() )
				.useGpu( config.useGpu().getValue() )
				.build();
		return params;
	}

	@Override
	protected OmniposePluginConfig createConfig( final ImagePlus imp )
	{
		final int nChannels = imp.getNChannels();
		final double pixelSize = imp.getCalibration().pixelWidth;
		final String units = imp.getCalibration().getUnit();
		return new OmniposePluginConfig( nChannels, pixelSize, units );
	}

	@SuppressWarnings( "unchecked" )
	@Override
	protected void process( final ImagePlus input, final int tOrigin )
	{
		progress.clear();
		final long startTime = System.currentTimeMillis();
		canceled = false;
		cancelReason = null;
		// Store the ROI in the source image for later.
		final Roi roi = imp.getRoi();

		// -1 means unknown.
		long nObjects = -1;
		long nTimePoints = 1;
		OmniposeOutput< UnsignedShortType > oo = null;

		try
		{
			// Convert config to Cellpose parameters.
			final OmniposeParameters params = toParams( config );

			// Create the runner if it doesn't exist or recreate it.
			if ( runner == null || !params.torchVersion.equals( previousTorchVersion ) )
			{
				listener = new ProgressApposeListener( progress );
				final ProgressApposeListener l = listener;
				final Consumer< TaskEvent > filteredListener = event -> {
					final String m = event.message;
					if ( seriesRun.get() && m != null && ( m.startsWith( "Segmenting..." ) || m.startsWith( "Segmentation done" ) ) )
						return;
					l.accept( event );
				};
				runner = OmniposeRunner.create( listener, filteredListener, params.torchVersion );
				runner.init();
				previousTorchVersion = params.torchVersion;
			}

			// ROI in the input. Might be different from the roi in the source
			// image, if this is a preview.
			Roi initialRoi = input.getRoi();
			if ( initialRoi != null )
				initialRoi = ( Roi ) initialRoi.clone();

			// Wrap input.
			@SuppressWarnings( "rawtypes" )
			final ImgPlus img = ApposeUtils.rawWraps( input );
			final AxisInfo inputAxes = ApposeUtils.getAxisInfo( img );

			// Exec.
			final long nt = inputAxes.nTimePoints( img );
			final UnsignedShortType outputType = new UnsignedShortType();
			if ( nt > 1 )
			{
				// We have a time series: we process time-point by time-point
				final long nT = nt;
				seriesRun.set( true );
				final OmniposeRunnerWrapper wrapper = new OmniposeRunnerWrapper( runner, d -> {
					progress.set( d );
					// Shown while the NEXT one runs.
					final long shown = Math.min( Math.round( d * nT ) + 1, nT );
					progress.message( String.format( "Segmenting time point %d of %d.", shown, nT ) );
				}, this::isCanceled );
				progress.message( String.format( "Segmenting time point 1 of %d.", nT ) );
				try
				{
					oo = wrapper.run( img, inputAxes, outputType, params );
				}
				finally
				{
					seriesRun.set( false );
				}
			}
			else
			{
				// Otherwise process in one go.
				runner.setInput( img, inputAxes, outputType );
				runner.run( params );
				oo = runner.getOutput();
			}
			nObjects = oo.nObjects;
			nTimePoints = nt;

			// To ImagePlus.
			final ImagePlus[] outputs = Omnipose.toImp( oo );

			// Post-process the outputs.
			progress.message( "Postprocessing outputs..." );
			for ( final ImagePlus out : outputs )
				postProcessOuput( input, out );

			// Unwrap the outputs and show them.
			final ImagePlus labels = outputs[ 0 ];
			if ( config.exportROIs().getValue() )
				toROIs( input, labels, config.getName(), tOrigin );
			if ( config.exportLabels().getValue() )
			{
				labels.setTitle( imp.getTitle() + "_Omnipose" );
				labels.show();
			}
			if ( config.exportFlows().getValue() && outputs.length > 1 )
			{
				final ImagePlus flows = outputs[ 1 ];
				flows.setTitle( imp.getTitle() + "_flows_Omnipose" );
				flows.show();
			}
		}
		catch ( final Exception e )
		{
			IJ.handleException( e );
		}
		finally
		{
			// Restore the ROI in the source image.
			imp.setRoi( roi );
			progress.clear();
			if ( isCanceled() )
			{
				if ( oo != null )
				{
					// Partial results were shown above.
					final long done = oo.labels.dimension( oo.labels.numDimensions() - 1 );
					progress.message( String.format( "Canceled: showing %d of %d time points.", done, nTimePoints ) );
				}
				else
					progress.message( "Canceled." );
				return;
			}
			final long endTime2 = System.currentTimeMillis();
			if ( nObjects >= 0 && nTimePoints > 1 )
				progress.message( String.format( "Omnipose done in %.1f s, %d objects in total across %d time points.", ( endTime2 - startTime ) / 1000., nObjects, nTimePoints ) );
			else if ( nObjects >= 0 )
				progress.message( String.format( "Omnipose done in %.1f s, %d objects found.", ( endTime2 - startTime ) / 1000., nObjects ) );
			else
				progress.message( String.format( "Done in %.1f s.", ( endTime2 - startTime ) / 1000. ) );
		}
	}

	/**
	 * Adds a hook the UI, so that we close the {@link #runner} when the UI is
	 * closed.
	 */
	@Override
	protected ConfigFrame showUI()
	{
		final ConfigFrame ui = super.showUI();
		ui.addWindowListener( new java.awt.event.WindowAdapter()
		{
			@Override
			public void windowClosed( final java.awt.event.WindowEvent e )
			{
				if ( runner != null )
				{
					runner.close();
					runner = null;
					listener = null;
				}
			}
		} );
		return ui;
	}

	// CANCELABLE methods

	/** Whether the run was canceled via the Stop button. */
	private volatile boolean canceled;

	/** The reason for the cancelation, or null if not canceled. */
	private volatile String cancelReason;

	@Override
	public boolean isCanceled()
	{
		return canceled;
	}

	@Override
	public void cancel( final String reason )
	{
		// Previews are not cancelable.
		if ( reason != null && reason.toLowerCase().contains( "preview" ) )
			return;
		canceled = true;
		cancelReason = reason;
	}

	@Override
	public String getCancelReason()
	{
		return cancelReason;
	}
}
