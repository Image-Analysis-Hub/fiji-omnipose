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

import java.util.function.Consumer;

import org.apposed.appose.BuildListener;
import org.apposed.appose.TaskEvent;

import fiji.plugin.trackmate.Logger;

/**
 * A listener for Appose processes that forwards events to a TrackMate logger.
 */
public class TrackMateApposeListener implements BuildListener, Consumer< TaskEvent >
{

	private final Logger logger;

	public TrackMateApposeListener( final Logger logger )
	{
		this.logger = logger;
	}

	@Override
	public void buildError( final String envName, final String text )
	{
		if ( text != null && text.contains( "The" ) && text.contains( "environment has been installed." ) )
			logger.log( "Python environment " + envName + " is ready.\n" );
		else if ( text.trim().startsWith( "DEBUG" ) || text.trim().startsWith( "INFO" ) )
			logger.log( text + '\n' );
	}

	@Override
	public void buildOutput( final String envName, final String text )
	{
		logger.setStatus( "[" + envName + "] " + text + '\n' );
	}

	@Override
	public void buildFinished( final String envName, final Throwable error )
	{
		if ( error != null )
			buildError( envName, error.getMessage() );
		else
			buildOutput( envName, "Build finished." );
	}

	@Override
	public void buildStarted( final String envName )
	{
		buildOutput( envName, "Build started." );
	}

	@Override
	public void buildProgress( final String envName, final String title, final long current, final long maximum )
	{
		logger.setStatus( "[" + envName + "] " + title );
		logger.setProgress( ( double ) current / maximum );
	}

	@Override
	public void accept( final TaskEvent event )
	{
		if ( event.message != null && !event.message.isEmpty() )
		{
			switch ( event.responseType )
			{
			case CRASH:
			case FAILURE:
				logger.error( event.responseType + " - " + event.message + '\n' );
				break;
			case UPDATE:
				logger.setStatus( event.message );
				break;
			default:
				logger.log( event.responseType + " - " + event.message + '\n' );
			}
		}
		if ( event.maximum > 0 )
			logger.setProgress( ( double ) event.current / event.maximum );
	}
}
