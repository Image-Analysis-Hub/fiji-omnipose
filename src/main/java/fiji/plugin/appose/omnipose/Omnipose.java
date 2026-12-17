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

import static org.scijava.ui.config.fiji.ApposeUtils.getAxisInfo;
import static org.scijava.ui.config.fiji.ApposeUtils.rawWraps;
import static org.scijava.ui.config.fiji.PostProcessUtils.clearOutsideRoi;
import static org.scijava.ui.config.fiji.PostProcessUtils.transferCalibration;
import static org.scijava.ui.config.fiji.PostProcessUtils.useGlasbeyDarkLUT;

import java.io.IOException;
import java.util.function.Consumer;

import org.apposed.appose.BuildException;
import org.apposed.appose.BuildListener;
import org.apposed.appose.TaskEvent;
import org.apposed.appose.TaskException;

import ij.CompositeImage;
import ij.ImagePlus;
import ij.gui.Roi;
import ij.process.StackStatistics;
import net.imagej.ImgPlus;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.appose.utils.AxisInfo;
import net.imglib2.img.display.imagej.ImageJFunctions;
import net.imglib2.omnipose.OmniposeOutput;
import net.imglib2.omnipose.OmniposeParameters;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.IntegerType;
import net.imglib2.type.numeric.integer.UnsignedByteType;

public class Omnipose
{

	@SuppressWarnings( { "rawtypes", "unchecked" } )
	public static ImagePlus[] omnipose(
			final ImagePlus imp,
			final OmniposeParameters params,
			final BuildListener buildListener,
			final Consumer< TaskEvent > listener ) throws BuildException, IOException, InterruptedException, TaskException
	{
		// Execute Omnipose.
		final ImgPlus input = rawWraps( imp );
		final AxisInfo inputAxes = getAxisInfo( input );
		final OmniposeOutput outputs = net.imglib2.omnipose.Omnipose.omnipose( input, inputAxes, params, buildListener, listener );

		// Post-processing: transfer calibration and clear outside ROI.
		final ImagePlus[] imps = toImp( outputs );
		for ( final ImagePlus out : imps )
		{
			Roi inputRoi = imp.getRoi();
			if ( inputRoi != null )
				inputRoi = ( Roi ) inputRoi.clone();
			transferCalibration( imp, out, inputRoi );
			clearOutsideRoi( out, inputRoi );
		}
		imps[ 0 ].setTitle( imp.getTitle() + "_Omnipose" );
		if ( params.computeFlows )
			imps[ 1 ].setTitle( imp.getTitle() + "_flows_Omnipose" );
		return imps;
	}

	public static < R extends IntegerType< R > & NativeType< R > > ImagePlus[] toImp( final OmniposeOutput< R > outputs )
	{
		final RandomAccessibleInterval< R > labels = outputs.labels;
		final ImagePlus labelsImp = ImageJFunctions.wrap( labels, "labels" );

		// Set dimensionality. We assume output are always XYCZT.
		final AxisInfo axesLabels = outputs.axesLabels;
		final int nC = ( int ) axesLabels.nChannels( labels );
		final int nZ = ( int ) axesLabels.nZ( labels );
		final int nT = ( int ) axesLabels.nTimePoints( labels );
		labelsImp.setDimensions( nC, nZ, nT );
		labelsImp.getCalibration().xOrigin = labels.min( 0 );
		labelsImp.getCalibration().yOrigin = labels.min( 1 );

		// Set display range and LUT.
		final StackStatistics stats = new StackStatistics( labelsImp );
		labelsImp.setDisplayRange( stats.min, stats.max );
		useGlasbeyDarkLUT( labelsImp );

		// Deal with the flows.
		if ( outputs.flows != null )
		{
			final RandomAccessibleInterval< UnsignedByteType > flows = outputs.flows;
			ImagePlus flowsImp = ImageJFunctions.wrap( flows, "flows" );

			final AxisInfo axesFlows = outputs.axesFlows;
			final int nCFlows = ( int ) axesFlows.nChannels( flows );
			final int nZFlows = ( int ) axesFlows.nZ( flows );
			final int nTFlows = ( int ) axesFlows.nTimePoints( flows );
			flowsImp.setDimensions( nCFlows, nZFlows, nTFlows );
			flowsImp.getCalibration().xOrigin = labels.min( 0 );
			flowsImp.getCalibration().yOrigin = labels.min( 1 );
			flowsImp.getProcessor().resetMinAndMax();
			flowsImp = new CompositeImage( flowsImp );
			flowsImp.setDisplayMode( CompositeImage.COMPOSITE );
			return new ImagePlus[] { labelsImp, flowsImp };
		}
		return new ImagePlus[] { labelsImp };
	}

	private Omnipose()
	{}
}
