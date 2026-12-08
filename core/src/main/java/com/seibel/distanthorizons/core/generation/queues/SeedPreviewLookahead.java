package com.seibel.distanthorizons.core.generation.queues;

import com.seibel.distanthorizons.core.file.fullDatafile.V2.RadiusScope;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;

/** A short horizontal projection of integrated SeedGen travel. */
public final class SeedPreviewLookahead
{
	public static final long SAMPLE_INTERVAL_MS = 100;
	private static final long MAX_SAMPLE_AGE_MS = 300;
	private static final int MAX_LOOKAHEAD_BLOCKS = 256;
	private static final int LOOKAHEAD_SECONDS = 6;
	private static final int NEAR_BLOCKS = 32;
	private static final int CORRIDOR_HALF_WIDTH = 48;
	private static final int MAX_COARSENING_DISTANCE = 1024;

	private final DhBlockPos2D origin;
	private final long sampledAtMs;
	private final DhBlockPos2D ahead;
	private final DhBlockPos2D refinementCenter;
	private final DhBlockPos2D corridorEnd;

	private SeedPreviewLookahead(DhBlockPos2D origin, long sampledAtMs, DhBlockPos2D ahead,
		DhBlockPos2D refinementCenter, DhBlockPos2D corridorEnd)
	{
		this.origin = origin;
		this.sampledAtMs = sampledAtMs;
		this.ahead = ahead;
		this.refinementCenter = refinementCenter;
		this.corridorEnd = corridorEnd;
	}

	public static SeedPreviewLookahead sample(DhBlockPos2D previous, long previousMs, DhBlockPos2D current, long nowMs,
		double firstCoarseningDistance)
	{
		long elapsed = nowMs - previousMs;
		if (previous == null || elapsed < SAMPLE_INTERVAL_MS || elapsed > MAX_SAMPLE_AGE_MS)
		{
			return null;
		}
		double dx = (double) current.x - previous.x;
		double dz = (double) current.z - previous.z;
		double distance = Math.hypot(dx, dz);
		double speed = 1000.0 * distance / elapsed;
		if (speed < 20 || speed > 100)
		{
			return null;
		}
		double lead = Math.min(MAX_LOOKAHEAD_BLOCKS, speed * LOOKAHEAD_SECONDS);
		double coarsening = Math.min(MAX_COARSENING_DISTANCE, firstCoarseningDistance);
		double unitX = dx / distance;
		double unitZ = dz / distance;
		// The first coarser ring moves with the player. Give the strip it will cross its own priority.
		return new SeedPreviewLookahead(current, nowMs, project(current, unitX, unitZ, lead),
			project(current, unitX, unitZ, coarsening + lead / 2), project(current, unitX, unitZ, coarsening + lead));
	}

	private static DhBlockPos2D project(DhBlockPos2D origin, double unitX, double unitZ, double blocks)
	{
		return new DhBlockPos2D(origin.x + (int) Math.round(unitX * blocks), origin.z + (int) Math.round(unitZ * blocks));
	}

	public boolean isCurrent(DhBlockPos2D target, long nowMs)
	{
		return nowMs - this.sampledAtMs <= MAX_SAMPLE_AGE_MS && this.origin.chebyshevDist(target) <= NEAR_BLOCKS;
	}

	public boolean intersectsCorridor(long pos)
	{
		double dx = this.corridorEnd.x - this.origin.x;
		double dz = this.corridorEnd.z - this.origin.z;
		double targetX = (double) DhSectionPos.getCenterBlockPosX(pos) - this.origin.x;
		double targetZ = (double) DhSectionPos.getCenterBlockPosZ(pos) - this.origin.z;
		double projection = (targetX * dx + targetZ * dz) / (dx * dx + dz * dz);
		if (projection <= 0)
		{
			return false;
		}
		double fraction = Math.min(1.0, projection);
		double padding = DhSectionPos.getBlockWidth(pos) / 2.0 + CORRIDOR_HALF_WIDTH;
		return Math.abs(targetX - fraction * dx) <= padding && Math.abs(targetZ - fraction * dz) <= padding;
	}

	public DhBlockPos2D ahead() { return this.ahead; }

	public static int priorityDistance(long pos, DhBlockPos2D target, SeedPreviewLookahead lookahead)
	{
		int distance = RadiusScope.distanceToSection(pos, target);
		if (lookahead == null || distance <= NEAR_BLOCKS || !lookahead.intersectsCorridor(pos))
		{
			return distance;
		}
		int projectedDistance = Math.min(RadiusScope.distanceToSection(pos, lookahead.ahead),
			RadiusScope.distanceToSection(pos, lookahead.refinementCenter));
		return Math.min(distance, NEAR_BLOCKS + 1 + projectedDistance);
	}

	public static int compare(long left, long right, DhBlockPos2D target, SeedPreviewLookahead lookahead)
	{
		int distance = Integer.compare(priorityDistance(left, target, lookahead), priorityDistance(right, target, lookahead));
		return distance == 0 ? Byte.compare(DhSectionPos.getDetailLevel(left), DhSectionPos.getDetailLevel(right)) : distance;
	}
}
