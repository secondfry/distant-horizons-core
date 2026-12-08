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

import com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** Tracks native surface work independently of other dimensions sharing the executor. */
final class SurfaceGenerationTasks
{
	private final Set<Task> pending = new HashSet<>();
	private final CompletableFuture<Void> drained = new CompletableFuture<>();
	private boolean stopping;
	private int running;

	CompletableFuture<Void> submit(Executor executor, Runnable action)
	{
		Task task = new Task(executor, action);
		synchronized (this)
		{
			if (this.stopping)
			{
				task.result.cancel(false);
				return task.result;
			}
			this.pending.add(task);
		}

		try
		{
			executor.execute(task);
			synchronized (this)
			{
				if (this.stopping)
				{
					task.removeFromExecutor();
				}
			}
		}
		catch (RejectedExecutionException e)
		{
			synchronized (this)
			{
				this.pending.remove(task);
			}
			task.result.completeExceptionally(e);
		}
		return task.result;
	}

	CompletableFuture<Void> stop()
	{
		ArrayList<Task> canceled;
		boolean allDrained;
		synchronized (this)
		{
			this.stopping = true;
			canceled = new ArrayList<>(this.pending);
			this.pending.clear();
			allDrained = this.running == 0;
		}
		for (Task task : canceled)
		{
			task.removeFromExecutor();
			task.result.cancel(false);
		}
		if (allDrained)
		{
			this.drained.complete(null);
		}
		return this.drained;
	}

	private final class Task implements Runnable
	{
		private final Executor executor;
		private final Runnable action;
		private final CompletableFuture<Void> result = new CompletableFuture<>();

		Task(Executor executor, Runnable action)
		{
			this.executor = executor;
			this.action = action;
		}

		void removeFromExecutor()
		{
			if (this.executor instanceof PriorityTaskPicker.Executor)
			{
				((PriorityTaskPicker.Executor) this.executor).remove(this);
			}
		}

		@Override
		public void run()
		{
			synchronized (SurfaceGenerationTasks.this)
			{
				if (!pending.remove(this))
				{
					return;
				}
				running++;
			}
			try
			{
				this.action.run();
				this.result.complete(null);
			}
			catch (Throwable e)
			{
				this.result.completeExceptionally(e);
			}
			finally
			{
				boolean allDrained;
				synchronized (SurfaceGenerationTasks.this)
				{
					allDrained = --running == 0 && stopping;
				}
				if (allDrained)
				{
					drained.complete(null);
				}
			}
		}
	}
}
