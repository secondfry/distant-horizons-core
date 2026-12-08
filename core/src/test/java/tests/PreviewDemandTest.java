/*
 *    This file is part of the Distant Horizons mod
 *    licensed under the GNU LGPL v3 License.
 *
 *    Copyright (C) 2020 James Seibel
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

package tests;

import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreviewDemandTest
{
	@Test
	public void splitChildrenSupplyOnlyTheirDemandedLeaf() throws Exception
	{
		Method wanted = LodQuadTree.class.getDeclaredMethod("isInPreviewDemand", Map.class, long.class);
		wanted.setAccessible(true);
		long leaf = DhSectionPos.encode((byte) 8, -2, 3);
		Map<Long, Object> demand = Collections.singletonMap(leaf, new Object());

		assertTrue((boolean) wanted.invoke(null, demand, leaf));
		assertTrue((boolean) wanted.invoke(null, demand, DhSectionPos.encode((byte) 7, -4, 7)));
		assertTrue((boolean) wanted.invoke(null, demand, DhSectionPos.encode((byte) 6, -8, 15)));
		assertFalse((boolean) wanted.invoke(null, demand, DhSectionPos.encode((byte) 7, -3, 8)));
		assertFalse((boolean) wanted.invoke(null, demand, DhSectionPos.getParentPos(leaf)));
		assertFalse((boolean) wanted.invoke(null, Collections.emptyMap(), leaf));
	}
}
