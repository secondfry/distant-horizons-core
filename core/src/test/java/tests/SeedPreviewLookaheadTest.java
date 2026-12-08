package tests;

import com.seibel.distanthorizons.core.generation.queues.SeedPreviewLookahead;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class SeedPreviewLookaheadTest
{
	private static final int MEDIUM_BLOCK_FIRST_COARSENING = 384;
	@Test
	public void flightBringsFutureFineTerrainForwardWithoutDisplacingNearbyTerrain()
	{
		DhBlockPos2D origin = new DhBlockPos2D(0, 0);
		SeedPreviewLookahead east = SeedPreviewLookahead.sample(new DhBlockPos2D(-3, 0), 0, origin, 100, MEDIUM_BLOCK_FIRST_COARSENING);
		assertNotNull(east);
		assertEquals(180, east.ahead().x);
		long nearby = DhSectionPos.encode((byte) 6, 0, 0);
		long ahead = DhSectionPos.encode((byte) 6, 2, 0);
		long behind = DhSectionPos.encode((byte) 6, -2, 0);
		long side = DhSectionPos.encode((byte) 6, 0, 1);
		long coarseAhead = DhSectionPos.encode((byte) 7, 1, 0);
		List<Long> jobs = Arrays.asList(nearby, ahead, behind, side, coarseAhead);
		List<Long> baseline = new ArrayList<>(jobs);
		baseline.sort((a, b) -> SeedPreviewLookahead.compare(a, b, origin, null));
		List<Long> flight = new ArrayList<>(jobs);
		flight.sort((a, b) -> SeedPreviewLookahead.compare(a, b, origin, east));

		assertEquals(3, baseline.indexOf(ahead));
		assertEquals(1, flight.indexOf(ahead));
		assertEquals(Long.valueOf(nearby), flight.get(0));
		assertTrue(flight.indexOf(ahead) < flight.indexOf(coarseAhead));
		assertTrue(east.intersectsCorridor(ahead));
		assertFalse(east.intersectsCorridor(behind));
		assertFalse(east.intersectsCorridor(DhSectionPos.encode((byte) 6, 2, 4)));
	}

	@Test
	public void mediumQualityPromotesFineSectionsAtTheRefinementBoundary()
	{
		DhBlockPos2D origin = new DhBlockPos2D(0, 0);
		SeedPreviewLookahead east = SeedPreviewLookahead.sample(new DhBlockPos2D(-3, 0), 0, origin, 100, MEDIUM_BLOCK_FIRST_COARSENING);
		long finerBoundary = DhSectionPos.encode((byte) 6, 6, 0);
		long side = DhSectionPos.encode((byte) 6, 0, 1);
		assertTrue(east.intersectsCorridor(finerBoundary));
		assertTrue(SeedPreviewLookahead.compare(finerBoundary, side, origin, east) < 0);
		assertFalse(east.intersectsCorridor(DhSectionPos.encode((byte) 6, 12, 0)));
	}

	@Test
	public void turnDiscardsOldTravelAndTeleportRequiresANewSample()
	{
		DhBlockPos2D origin = new DhBlockPos2D(-11101, -5073);
		SeedPreviewLookahead west = SeedPreviewLookahead.sample(new DhBlockPos2D(-11098, -5073), 100, origin, 200, MEDIUM_BLOCK_FIRST_COARSENING);
		assertNotNull(west);
		assertEquals(-11281, west.ahead().x);
		SeedPreviewLookahead east = SeedPreviewLookahead.sample(new DhBlockPos2D(-11104, -5073), 0, origin, 100, MEDIUM_BLOCK_FIRST_COARSENING);
		long oldForward = DhSectionPos.encode((byte) 6, -171, -80);
		long newForward = DhSectionPos.encode((byte) 6, -177, -80);
		assertTrue(SeedPreviewLookahead.compare(oldForward, newForward, origin, east) < 0);
		assertTrue(SeedPreviewLookahead.compare(newForward, oldForward, origin, west) < 0);
		assertTrue(west.isCurrent(origin, 250));
		assertFalse(west.isCurrent(origin, 501));

		DhBlockPos2D teleport = new DhBlockPos2D(500, 500);
		assertFalse(west.isCurrent(teleport, 250));
		assertNull(SeedPreviewLookahead.sample(origin, 200, teleport, 300, MEDIUM_BLOCK_FIRST_COARSENING));
		assertNull(SeedPreviewLookahead.sample(teleport, 300, teleport, 400, MEDIUM_BLOCK_FIRST_COARSENING));
		SeedPreviewLookahead again = SeedPreviewLookahead.sample(teleport, 400, new DhBlockPos2D(503, 500), 500, MEDIUM_BLOCK_FIRST_COARSENING);
		assertNotNull(again);
		assertEquals(683, again.ahead().x);
	}

	@Test
	public void fasterTravelHasBoundedLookahead()
	{
		DhBlockPos2D origin = new DhBlockPos2D(0, 0);
		SeedPreviewLookahead fast = SeedPreviewLookahead.sample(new DhBlockPos2D(-8, 0), 0, origin, 100, MEDIUM_BLOCK_FIRST_COARSENING);
		assertNotNull(fast);
		assertEquals(256, fast.ahead().x);
	}
}
