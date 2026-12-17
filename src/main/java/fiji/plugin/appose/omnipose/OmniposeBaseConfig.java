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

import org.scijava.ui.config.Parameters.BooleanParam;
import org.scijava.ui.config.Parameters.ChoiceParam;
import org.scijava.ui.config.Parameters.DoubleParam;
import org.scijava.ui.config.Parameters.EnumParam;
import org.scijava.ui.config.Parameters.IntParam;
import org.scijava.ui.config.Parameters.PathParam;

import fiji.plugin.trackmate.util.config.TrackMateConfigurator;
import net.imglib2.omnipose.OmniposeBuiltinModels;

public class OmniposeBaseConfig extends TrackMateConfigurator
{

	private final EnumParam< OmniposeBuiltinModels > builtinModel;

	private final PathParam customModel;

	private final SelectableParameters builtinOrCustom;

	private final DoubleParam diameter;

	private final DoubleParam flowThreshold;

	private final DoubleParam maskThreshold;

	private final IntParam minSize;

	private final BooleanParam normalize;

	private final IntParam nIter;

	private final DoubleParam tileOverlap;

	private final BooleanParam do3Dseg;

	private final DoubleParam stitchThreshold;

	private final BooleanParam useGpu;

	private final ChoiceParam torchVersion;

	private final IntParam channel;

	public OmniposeBaseConfig( final int nChannels, final double pixelSize, final String units )
	{
		super( "Omnipose", "https://imagej.net/plugins/fiji-omnipose" );

		// Choice among an enum.
		this.builtinModel = addEnumParameter( OmniposeBuiltinModels.class )
				.key( "BUILTIN_MODEL" )
				.name( "Builtin model" )
				.help( "Select a builtin model to use. " )
				.get();

		// File path.
		this.customModel = addPathParameter()
				.key( "CUSTOM_MODEL_PATH" )
				.defaultValue( "" ) // Better than null.
				.name( "Path to custom model" )
				.help( "Path to a custom Cellpose model. " )
				.get();

		// One or the other, but not both.
		this.builtinOrCustom = addSelectableParameters()
				.key( "BUILTIN_OR_CUSTOM" )
				.add( builtinModel )
				.add( customModel )
				.get();

		/*
		 * Channels. WARNING: In this fiji plugin, we only let users set one
		 * channel. I reasoned that this would be best since we will be using
		 * mainly the Omnipose models here.
		 */
		this.channel = addIntParameter()
				.key( "CHANNELs" )
				.name( "Main channel" )
				.help( "The main channel to segment. Select 0 to use a grayscale blend of all channels." )
				.defaultValue( 1 )
				.min( 0 )
				.max( nChannels )
				.get();

		// Diameter param is in pixel, but we want to display it in physical
		// units. So we set a translator that converts between the two.
		this.diameter = addDoubleParameter()
				.key( "DIAMETER" )
				.name( "Diameter" )
				.help( "<html>Estimated diameter of objects, in physical units "
						+ "(stored in pixel size internally). " +
						"Set to 0 to let Omnipose estimate it automatically.</html>" )
				.units( units )
				.defaultValue( 10. )
				.min( 0. ) // But no max
				.get();

		setDisplayTranslator( diameter, d -> d * pixelSize, d -> d / pixelSize );

		/*
		 * Advanced parameters.
		 */

		this.flowThreshold = addDoubleParameter()
				.key( "FLOW_THRESHOLD" )
				.name( "Flow threshold" )
				.help( "<html>Threshold for flow error filtering. Lower = more masks (permissive), Higher = fewer masks (strict).</html>" )
				.defaultValue( 0.4 )
				.min( 0. )
				.max( 3. )
				.get();

		this.maskThreshold = addDoubleParameter()
				.key( "MASK_THRESHOLD" )
				.name( "Mask threshold" )
				.help( "<html>This threshold is applied to the distance "
						+ "transform output of Omnipose to seed cell masks "
						+ "pixels for running dynamics. The default is "
						+ "mask_threshold=0.0. Decrease this threshold if "
						+ "you are getting too few masks or if masks do not "
						+ "cover the entire cell.</html>" )
				.defaultValue( 0.0 )
				.min( -6. )
				.max( 6. )
				.get();

		this.minSize = addIntParameter()
				.key( "MIN_SIZE" )
				.name( "Minimum size" )
				.help( "Objects smaller than this are removed." )
				.defaultValue( 15 )
				.min( 0 )
				.units( "pixels" )
				.get();

		this.normalize = addBooleanParameter()
				.key( "NORMALIZE" )
				.name( "Normalize" )
				.help( "Normalize intensities in all channels." )
				.defaultValue( true )
				.get();

		this.nIter = addIntParameter()
				.key( "N_ITER" )
				.name( "N iterations" )
				.help( "Number of iterations for dynamics computation. "
						+ "If 0, it is set proportional to the diameter. " )
				.defaultValue( 0 )
				.min( 0 )
				.get();

		this.tileOverlap = addDoubleParameter()
				.key( "TILE_OVERLAP" )
				.name( "Tile overlap" )
				.help( "<html>Fraction of overlap of tiles.</html>" )
				.defaultValue( 0.1 )
				.min( 0. )
				.get();

		addGroup( "Advanced parameters" )
				.add( flowThreshold )
				.add( maskThreshold )
				.add( minSize )
				.add( normalize )
				.add( nIter )
				.add( tileOverlap )
				.collapsed( true )
				.get();

		/*
		 * 3D group.
		 */

		this.do3Dseg = addBooleanParameter()
				.key( "MODE_3D" )
				.name( "3D segmentation" )
				.help( "<html>How to handle 3D images for segmentation. "
						+ "If set, will use Omnipose 3D segmentation. "
						+ "Otherwise, segment each 2D plane and stitch objects in Z. See the 'Stitch threshold' parameter."
						+ "</html>" )
				.defaultValue( false )
				.get();

		this.stitchThreshold = addDoubleParameter()
				.key( "STITCH_THRESHOLD" )
				.name( "Stitch threshold" )
				.help( "<html>When in 2D+stitch 3D mode, this threshold is used to decide whether to stitch "
						+ "two objects across planes. Lower = more stitching (permissive), "
						+ "Higher = less stitching (strict).</html>" )
				.defaultValue( 0. )
				.min( 0. )
				.max( 1. )
				.get();

		addGroup( "3D options" )
				.add( do3Dseg )
				.add( stitchThreshold )
				.collapsed( true )
				.get();

		/*
		 * GPU stuff.
		 */

		this.useGpu = addBooleanParameter()
				.key( "USE_GPU" )
				.name( "Use GPU" )
				.help( "If set, Cellpose will try to use the GPU. If not available, it will fallback to CPU." )
				.defaultValue( true )
				.get();

		this.torchVersion = addChoiceParameter()
				.key( "TORCH_VERSION" )
				.name( "Torch version" )
				.help( "On Windows and Linux, control which torch / cuda version to use." )
				.addChoice( "cpu" )
				.addChoice( "cu126" )
				.addChoice( "cu130" )
				.defaultValue( "cpu" )
				.get();

		addGroup( "GPU options" )
				.add( useGpu )
				.add( torchVersion )
				.collapsed( true )
				.get();

		addIcon( net.imglib2.omnipose.Omnipose.omniposeLogo64().getImage() );
//		addIcon( net.imglib2.omnipose.Omnipose.omniposeLogo().getImage() );
	}

	public EnumParam< OmniposeBuiltinModels > builtinModel()
	{
		return builtinModel;
	}

	public PathParam customModel()
	{
		return customModel;
	}

	public SelectableParameters builtinOrCustom()
	{
		return builtinOrCustom;
	}

	public DoubleParam diameter()
	{
		return diameter;
	}

	public IntParam channel()
	{
		return channel;
	}

	public DoubleParam flowThreshold()
	{
		return flowThreshold;
	}

	public DoubleParam maskThreshold()
	{
		return maskThreshold;
	}

	public IntParam minSize()
	{
		return minSize;
	}

	public BooleanParam normalize()
	{
		return normalize;
	}

	public DoubleParam tileOverlap()
	{
		return tileOverlap;
	}

	public BooleanParam do3D()
	{
		return do3Dseg;
	}

	public DoubleParam stitchThreshold()
	{
		return stitchThreshold;
	}

	public IntParam nIter()
	{
		return nIter;
	}

	public BooleanParam useGpu()
	{
		return useGpu;
	}

	public ChoiceParam torchVersion()
	{
		return torchVersion;
	}
}
