package tests;

import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker;
import com.seibel.distanthorizons.core.config.eventHandlers.presets.ThreadPresetConfigEventHandler;
import com.seibel.distanthorizons.core.config.types.ConfigEntry;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class PriorityTaskPickerShutdownTest
{
	@BeforeClass
	public static void initializeConfig()
	{
		ThreadPresetConfigEventHandler.getDefaultThreadCount();
	}

	@Test
	public void closedWorldDiscardsPausedTasksBeforeNextWorldStarts() throws Exception
	{
		PriorityTaskPicker oldWorld = new PriorityTaskPicker();
		PriorityTaskPicker.Executor oldWorldGen = oldWorld.createExecutor("World Gen", Thread.NORM_PRIORITY, () -> false);
		Future<?> oldTask = oldWorldGen.submit(() -> fail("Old world's queued generation ran"));
		oldWorld.shutdownNow();

		PriorityTaskPicker newWorld = new PriorityTaskPicker();
		try
		{
			PriorityTaskPicker.Executor newWorldGen = newWorld.createExecutor("World Gen");
			CountDownLatch freshTask = new CountDownLatch(1);
			newWorldGen.execute(freshTask::countDown);
			assertTrue("New world's generation stalled", freshTask.await(5, TimeUnit.SECONDS));
			assertEquals("Closed world retained pending generation", 0, oldWorldGen.getQueueSize());
			assertTrue("Pending generation future never completed", oldTask.isCancelled());
		}
		finally
		{
			newWorld.shutdownNow();
		}
	}

	@Test
	public void forcedShutdownDiscardsRawWorkerTasks() throws Exception
	{
		ConfigEntry<Integer> threadCount = Config.Common.MultiThreading.numberOfThreads;
		int previousThreadCount = threadCount.get();
		threadCount.setWithoutFiringEvents(1);
		PriorityTaskPicker picker = new PriorityTaskPicker();
		CountDownLatch release = new CountDownLatch(1);
		try
		{
			PriorityTaskPicker.Executor executor = picker.createExecutor("Render Loader");
			CountDownLatch workerStarted = new CountDownLatch(1);
			executor.runTask(() ->
			{
				workerStarted.countDown();
				try
				{
					release.await();
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
				}
			});
			assertTrue(workerStarted.await(5, TimeUnit.SECONDS));
			AtomicBoolean rawRenderTaskRan = new AtomicBoolean();
			FutureTask<Void> rawFuture = new FutureTask<>(() -> rawRenderTaskRan.set(true), null);
			executor.runTask(rawFuture);

			picker.shutdownNow();

			assertFalse("Forced shutdown ran the stale render task", rawRenderTaskRan.get());
			assertTrue("Forced shutdown did not cancel the raw future", rawFuture.isCancelled());
		}
		finally
		{
			release.countDown();
			picker.shutdownNow();
			threadCount.setWithoutFiringEvents(previousThreadCount);
		}
	}

	@Test
	public void changingThreadSettingsDoesNotReviveStoppedExecutor()
	{
		PriorityTaskPicker picker = new PriorityTaskPicker();
		PriorityTaskPicker.Executor oldWorldGen = picker.createExecutor("World Gen");
		picker.shutdownNow();

		ConfigEntry<Integer> threadCount = Config.Common.MultiThreading.numberOfThreads;
		threadCount.setWithoutSaving(threadCount.get());
		assertTrue("Thread settings revived the stopped executor", oldWorldGen.isShutdown());
		assertThrows(RejectedExecutionException.class, () -> oldWorldGen.execute(() -> {}));
	}
}
