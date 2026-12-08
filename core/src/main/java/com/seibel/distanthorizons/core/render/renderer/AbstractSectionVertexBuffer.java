package com.seibel.distanthorizons.core.render.renderer;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3i;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.BufferQuadGroup;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;

/** A section's vertices, in its own buffer until its region is packed. */
public abstract class AbstractSectionVertexBuffer<TBuffer> implements IDhApiVertexBufferWrapper
{
	private final AbstractRegionVertexAllocator<TBuffer> allocator;

	protected int vertexCount = 0;
	@Override
	public int getVertexCount() { return this.vertexCount; }

	private long regionPos;
	private DhApiVec3i sectionCornerBlockPos;
	/** null if this buffer isn't culled */
	@Nullable
	private ArrayList<BufferQuadGroup> quadGroups;
	/** call before uploading */
	public void setRegion(long regionPos, DhApiVec3i sectionCornerBlockPos, @Nullable ArrayList<BufferQuadGroup> quadGroups)
	{
		this.regionPos = regionPos;
		this.sectionCornerBlockPos = sectionCornerBlockPos;
		this.quadGroups = quadGroups;
	}
	public DhApiVec3i getSectionCornerBlockPos() { return this.sectionCornerBlockPos; }
	@Nullable
	public ArrayList<BufferQuadGroup> getQuadGroups() { return this.quadGroups; }

	/** null until uploaded */
	@Nullable
	private RegionVertexBuffer.Range<TBuffer> vertexRange = null;
	@Nullable
	public RegionVertexBuffer.Range<TBuffer> getVertexRange() { return this.vertexRange; }

	/** null if this buffer isn't culled */
	@Nullable
	private OcclusionRegion occlusionRegion = null;
	@Nullable
	public OcclusionRegion getOcclusionRegion() { return this.occlusionRegion; }
	public void setOcclusionRegion(@Nullable OcclusionRegion region) { this.occlusionRegion = region; }

	/** false if this buffer can't be drawn right now */
	public boolean canDraw() { return this.vertexRange != null; }



	protected AbstractSectionVertexBuffer(AbstractRegionVertexAllocator<TBuffer> allocator) { this.allocator = allocator; }



	private void freeVertexRange()
	{
		if (this.vertexRange != null)
		{
			this.allocator.free(this.vertexRange);
			this.vertexRange = null;
		}
	}

	@Override
	public void uploadVertexBuffer(ByteBuffer vertexBuffer, int vertexCount)
	{
		// replaces the old vertices
		this.freeVertexRange();

		this.vertexCount = vertexCount;
		if (vertexCount != 0)
		{
			int bytesPerVertex = vertexBuffer.remaining() / vertexCount;
			this.vertexRange = this.allocator.allocate(this.regionPos, this.sectionCornerBlockPos, vertexBuffer, bytesPerVertex);
		}
	}

	/** call on the render thread */
	@Override
	public void close() { this.freeVertexRange(); }

}
