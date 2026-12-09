package com.periut.cladblocks.client;

import com.periut.cladblocks.CladBlocks;
import com.periut.retroapi.entrypoint.RetroClientModInitializer;
import com.periut.retroapi.register.rendertype.RenderType;

/** Attaches the clad renderer. The render type id itself is registered on both sides. */
public class CladBlocksClient implements RetroClientModInitializer {

	@Override
	public void initRetroClient() {
		CladRenderer renderer = new CladRenderer();
		RenderType.attach(CladBlocks.CLAD_RENDER_TYPE, renderer);
		// The flat-item type draws its BLOCK form exactly like the others; the only thing it does
		// differently is in the inventory, where RetroAPI hands it to the sprite path instead.
		RenderType.attach(CladBlocks.CLAD_FLAT_RENDER_TYPE, renderer);
		ShapePickerClient.init();
	}
}
