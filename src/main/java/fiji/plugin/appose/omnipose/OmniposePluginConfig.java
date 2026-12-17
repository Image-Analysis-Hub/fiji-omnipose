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
