/*
 *    This file is part of the Distant Horizons mod
 *    licensed under the GNU LGPL v3 License.
 *
 *    Copyright (C) 2021 Tom Lee (TomTheFurry) & James Seibel (Original code)
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU Lesser General Public License as published by
 *    the Free Software Foundation, version 3.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU Lesser General Public License for more details.
 *
 *    You should have received a copy of the GNU Lesser General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.seibel.distanthorizons.core.generation;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class SurfaceGenerationTasksTest
{
	@Test
	public void stoppingOneDimensionSkipsOnlyItsQueuedWork()
	{
		SurfaceGenerationTasks end = new SurfaceGenerationTasks();
		SurfaceGenerationTasks overworld = new SurfaceGenerationTasks();
		Queue<Runnable> shared = new ArrayDeque<>();
		CompletableFuture<Void> canceled = end.submit(shared::add, () -> fail("closed generator ran"));
		AtomicBoolean completed = new AtomicBoolean();
		CompletableFuture<Void> retained = overworld.submit(shared::add, () -> completed.set(true));

		assertTrue(end.stop().isDone());
		assertTrue(canceled.isCancelled());
		assertTrue(end.submit(shared::add, () -> fail("generation accepted after close")).isCancelled());
		while (!shared.isEmpty())
		{
			shared.remove().run();
		}
		retained.join();
		assertTrue(completed.get());
	}

	@Test
	public void closingResourceWaitsForTheActiveWrite() throws Exception
	{
		SurfaceGenerationTasks owner = new SurfaceGenerationTasks();
		Queue<Runnable> shared = new ArrayDeque<>();
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch finish = new CountDownLatch(1);
		AtomicBoolean sourceClosed = new AtomicBoolean();

		CompletableFuture<Void> request = owner.submit(shared::add, () ->
		{
			started.countDown();
			try
			{
				assertTrue(finish.await(5, TimeUnit.SECONDS));
				assertFalse(sourceClosed.get());
			}
			catch (InterruptedException e)
			{
				throw new AssertionError(e);
			}
		});
		Thread worker = new Thread(shared.remove());
		worker.start();
		CompletableFuture<Void> closing;
		try
		{
			assertTrue(started.await(5, TimeUnit.SECONDS));
			closing = owner.stop().thenRun(() -> sourceClosed.set(true));
			assertFalse(closing.isDone());
			assertFalse(request.isDone());
		}
		finally
		{
			finish.countDown();
			worker.join(5000);
		}
		request.get(5, TimeUnit.SECONDS);
		closing.get(5, TimeUnit.SECONDS);
		assertTrue(sourceClosed.get());
	}

	@Test
	public void rejectedWorkSettlesTheRequest()
	{
		SurfaceGenerationTasks owner = new SurfaceGenerationTasks();
		CompletableFuture<Void> rejected = owner.submit(command ->
		{
			throw new RejectedExecutionException("fixture");
		}, () -> fail("rejected task ran"));
		assertTrue(rejected.isCompletedExceptionally());
		assertFalse(rejected.isCancelled());
		assertTrue(owner.stop().isDone());
	}
}
