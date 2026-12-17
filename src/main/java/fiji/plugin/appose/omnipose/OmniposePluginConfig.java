package fiji.plugin.appose.omnipose;

import org.scijava.ui.config.Parameters.BooleanParam;

public class OmniposePluginConfig extends OmniposeBaseConfig
{

	private final BooleanParam exportROIs;

	private final BooleanParam exportLabels;

	private final BooleanParam exportFlows;

	public OmniposePluginConfig( final int nChannels, final double pixelSize, final String units )
	{
		super( nChannels, pixelSize, units );

		/*
		 * Export group.
		 */

		this.exportROIs = addBooleanParameter()
				.key( "EXPORT_ROIS" )
				.name( "Export ROIs" )
				.help( "If set, ROIs will be computed from the labels output and added to the input image." )
				.defaultValue( true )
				.get();

		this.exportLabels = addBooleanParameter()
				.key( "EXPORT_LABELS" )
				.name( "Export label image" )
				.help( "If set, the label image will be shown." )
				.defaultValue( false )
				.get();

		this.exportFlows = addBooleanParameter()
				.key( "EXPORT_FLOWS" )
				.name( "Export flows" )
				.help( "If set, the Cellpose flows will be shown as a 3-channel image" )
				.defaultValue( false )
				.get();

		addGroup( "Export options" )
				.add( exportROIs )
				.add( exportLabels )
				.add( exportFlows )
				.collapsed( false )
				.get();
	}

	public BooleanParam exportROIs()
	{
		return exportROIs;
	}

	public BooleanParam exportLabels()
	{
		return exportLabels;
	}

	public BooleanParam exportFlows()
	{
		return exportFlows;
	}
}
