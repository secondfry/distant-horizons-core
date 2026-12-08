package tests;

import com.seibel.distanthorizons.core.config.eventHandlers.presets.ThreadPresetConfigEventHandler;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.generation.queues.WorldGenerationQueue;
import com.seibel.distanthorizons.core.generation.tasks.DataSourceRetrievalResult;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.render.renderer.DebugWireframeHandler;
import org.junit.BeforeClass;
import org.junit.Test;
import testItems.worldGeneratorInjection.objects.TestWorldGenerator;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WorldGenerationQueueShutdownTest
{
	@BeforeClass
	public static void initializeCore()
	{
		ThreadPresetConfigEventHandler.getDefaultThreadCount();
		if (SingletonInjector.INSTANCE.get(DebugWireframeHandler.class) == null)
		{
			SingletonInjector.INSTANCE.bind(DebugWireframeHandler.class, DebugWireframeHandler.INSTANCE);
		}
	}

	@Test
	public void closeCancelsRequestThatIsStillBeingValidated() throws Exception
	{
		BlockingGenerator generator = new BlockingGenerator();
		WorldGenerationQueue queue = new WorldGenerationQueue(generator, null);
		long pos = DhSectionPos.encode((byte) 6, 0, 0);
		generator.blockValidation = true;
		CompletableFuture<CompletableFuture<DataSourceRetrievalResult>> admission =
			CompletableFuture.supplyAsync(() -> queue.submitRetrievalTask(pos, (byte) 0));

		closeWhileValidating(queue, generator);
		assertTrue("Close orphaned a retrieval request", admission.get(5, TimeUnit.SECONDS).isCancelled());
		assertEquals(0, queue.getWaitingTaskCount());
	}

	@Test
	public void closeCancelsRequestWhileDispatchIsValidatingIt() throws Exception
	{
		Method dispatch = WorldGenerationQueue.class.getDeclaredMethod("tryStartNextWorldGenTask", DhBlockPos2D.class);
		dispatch.setAccessible(true);
		BlockingGenerator generator = new BlockingGenerator();
		WorldGenerationQueue queue = new WorldGenerationQueue(generator, null);
		long pos = DhSectionPos.encode((byte) 6, 0, 0);
		CompletableFuture<DataSourceRetrievalResult> request = queue.submitRetrievalTask(pos, (byte) 0);
		generator.blockValidation = true;
		CompletableFuture<Boolean> dispatchResult = CompletableFuture.supplyAsync(() ->
		{
			try
			{
				return (Boolean) dispatch.invoke(queue, DhBlockPos2D.ZERO);
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
		});

		try
		{
			assertTrue("Dispatch did not start validation", generator.entered.await(5, TimeUnit.SECONDS));
			queue.close();
			assertTrue("Request disappeared from shutdown's waiting and in-progress queues", request.isCancelled());
		}
		finally
		{
			generator.release.countDown();
		}
		assertEquals(false, dispatchResult.get(5, TimeUnit.SECONDS));
	}

	private static void closeWhileValidating(WorldGenerationQueue queue, BlockingGenerator generator) throws InterruptedException
	{
		try
		{
			assertTrue("Submission did not start validation", generator.entered.await(5, TimeUnit.SECONDS));
			queue.close();
		}
		finally
		{
			generator.release.countDown();
		}
	}

	private static final class BlockingGenerator extends TestWorldGenerator
	{
		final CountDownLatch entered = new CountDownLatch(1);
		final CountDownLatch release = new CountDownLatch(1);
		volatile boolean blockValidation;

		@Override
		public byte getSmallestDataDetailLevel()
		{
			if (this.blockValidation)
			{
				this.entered.countDown();
				try
				{
					assertTrue("Validation was never released", this.release.await(5, TimeUnit.SECONDS));
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
					throw new AssertionError(e);
				}
			}
			return 0;
		}
	}
}
