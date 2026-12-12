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
