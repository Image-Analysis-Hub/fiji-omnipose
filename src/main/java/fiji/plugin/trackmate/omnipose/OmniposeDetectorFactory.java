package fiji.plugin.trackmate.omnipose;

import java.util.Map;

import javax.swing.ImageIcon;

import org.scijava.plugin.Plugin;

import fiji.plugin.appose.omnipose.OmniposeTrackMateConfig;
import fiji.plugin.trackmate.detection.SpotDetectorConfigFactory;
import fiji.plugin.trackmate.detection.SpotDetectorFactory;
import fiji.plugin.trackmate.detection.SpotGlobalDetectorFactory;
import ij.ImagePlus;
import net.imagej.ImgPlus;
import net.imglib2.Interval;
import net.imglib2.omnipose.Omnipose;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.RealType;

@Plugin( type = SpotDetectorFactory.class )
public class OmniposeDetectorFactory< T extends RealType< T > & NativeType< T >, C extends OmniposeTrackMateConfig >
		implements SpotDetectorConfigFactory< T, OmniposeTrackMateConfig >, SpotGlobalDetectorFactory< T >
{

	/** A string key identifying this factory. */
	public static final String DETECTOR_KEY = "OMNIPOSE_DETECTOR";

	/** The pretty name of the target detector. */
	public static final String NAME = "Omnipose detector";

	public static final String DOC_OMNI_URL = "https://imagej.net/plugins/trackmate/detectors/trackmate-omnipose";

	/** An html information text. */
	public static final String INFO_TEXT = "<html>"
			+ "This detector relies on Omnipose to detect objects."
			+ "Omnipose models excel at detecting rod-shaped bacteria."
			+ "<p>"
			+ "If you use this detector for your work, please be so kind as to "
			+ "also cite the omnipose paper: <a href=\"https://doi.org/10.1038/s41592-022-01639-4\">Cutler, Kevin J., et al., "
			+ "'Omnipose: A High-Precision Morphology-Independent Solution for Bacterial Cell Segmentation.' "
			+ "Nature Methods 19, no. 11 (November 2022): 1438–48.</a>"
			+ "</html>";


	@Override
	public OmniposeTrackMateConfig createConfig( final ImagePlus imp )
	{
		final int nChannels = ( imp == null ) ? 1 : imp.getNChannels();
		final String units = ( imp == null ) ? "no input image" : imp.getCalibration().getUnit();
		final double pixelSize = ( imp == null ) ? 1. : imp.getCalibration().pixelWidth;
		return new OmniposeTrackMateConfig( nChannels, pixelSize, units );
	}

	@Override
	public OmniposeDetector< T > getDetector( final ImgPlus< T > img, final Map< String, Object > settings, final Interval interval )
	{
		final OmniposeTrackMateConfig config = createConfig( img );
		return new OmniposeDetector<>( img, interval, config );
	}

	@Override
	public boolean has2Dsegmentation()
	{
		return true;
	}

	@Override
	public boolean has3Dsegmentation()
	{
		return true;
	}

	@Override
	public ImageIcon getIcon()
	{
		return Omnipose.omniposeLogo64();
	}

	@Override
	public boolean forbidMultithreading()
	{
		/*
		 * We want to run one frame after another, because the inference for one
		 * frame takes all the resources anyway.
		 */
		return true;
	}

	@Override
	public String getKey()
	{
		return DETECTOR_KEY;
	}

	@Override
	public String getUrl()
	{
		return DOC_OMNI_URL;
	}

	@Override
	public String getInfoText()
	{
		return INFO_TEXT;
	}
}
