package fiji.plugin.trackmate.omnipose;

import fiji.plugin.trackmate.TrackMatePlugIn;
import ij.IJ;
import ij.ImageJ;
import ij.ImagePlus;

public class TrackMateOmniposeDemo
{

	public static void main( final String[] args )
	{
		ImageJ.main( args );
		final String filePath = "../imglib2-omnipose/samples/20230331_washed_XY1.ome-1_stabilized_cropped.tif";
		final ImagePlus imp = IJ.openImage( filePath );
		imp.show();

		new TrackMatePlugIn().run( "" );
	}
}
