package fiji.plugin.appose.omnipose;

import org.scijava.ui.config.Parameters.BooleanParam;
import org.scijava.ui.config.Parameters.DoubleParam;

public class OmniposeTrackMateConfig extends OmniposeBaseConfig
{

	private final BooleanParam simplifyContours;

	private final DoubleParam smoothingScale;

	public OmniposeTrackMateConfig( final int nChannels, final double pixelSize, final String units )
	{
		super( nChannels, pixelSize, units );
		this.simplifyContours = addSimplifyContour();
		this.smoothingScale = addSmoothContour( units );
	}

	public BooleanParam simplifyContours()
	{
		return simplifyContours;
	}

	public DoubleParam smoothingScale()
	{
		return smoothingScale;
	}
}
