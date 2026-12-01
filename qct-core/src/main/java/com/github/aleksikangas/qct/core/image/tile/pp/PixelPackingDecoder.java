/*
 * Copyright (c) 2026 Aleksi Kangas
 */

package com.github.aleksikangas.qct.core.image.tile.pp;

import com.github.aleksikangas.qct.core.exception.QctRuntimeException;
import com.github.aleksikangas.qct.core.image.tile.ImageTile;
import com.github.aleksikangas.qct.core.image.tile.color.SubPalette;
import com.github.aleksikangas.qct.core.image.tile.color.decoder.SubPaletteDecoder;
import com.github.aleksikangas.qct.core.utils.QctReader;

/**
 * Decoder of {@link ImageTile}s using {@link ImageTile.Encoding#PIXEL_PACKING}.
 *
 * @see PixelPackingEncoder
 */
public final class PixelPackingDecoder {
  public static ImageTile decode(final QctReader qctReader, final int byteOffset) {
    final SubPalette subPalette = SubPaletteDecoder.decode(qctReader, ImageTile.Encoding.PIXEL_PACKING, byteOffset);
    PixelPackingLayout.validateSubPalette(subPalette);
    final int pixelDataOffset = Math.toIntExact(byteOffset + 0x01L + subPalette.size());
    final int[][] paletteIndices = decodePixelData(qctReader, subPalette, pixelDataOffset);
    return new ImageTile(ImageTile.Encoding.PIXEL_PACKING, paletteIndices);
  }

  private static int[][] decodePixelData(final QctReader qctReader,
                                         final SubPalette subPalette,
                                         final int pixelDataByteOffset) {
    final int bitsPerPixel = subPalette.bitsRequiredToIndex();
    if (bitsPerPixel == 0) throw new QctRuntimeException("bitsPerPixel was 0, unable to decode Pixel-Packing tile");
    final int pixelsPerBlock = PixelPackingLayout.BLOCK_SIZE_BITS / bitsPerPixel;
    final int pixelDataByteCount = PixelPackingLayout.pixelDataByteCount(subPalette);
    final int[] packedBytes = qctReader.readBytes(pixelDataByteOffset, pixelDataByteCount);
    final int[][] paletteIndices = new int[ImageTile.HEIGHT][ImageTile.WIDTH];

    for (int pixelIndex = 0; pixelIndex < ImageTile.PIXEL_COUNT; ++pixelIndex) {
      final int firstBitOffset = (pixelIndex / pixelsPerBlock) * PixelPackingLayout.BLOCK_SIZE_BITS +
                                 (pixelIndex % pixelsPerBlock) * bitsPerPixel;
      int subPaletteIndex = 0;
      for (int bit = 0; bit < bitsPerPixel; ++bit) {
        final int bitOffset = firstBitOffset + bit;
        if ((packedBytes[bitOffset / Byte.SIZE] & (1 << (bitOffset % Byte.SIZE))) != 0) {
          subPaletteIndex |= 1 << bit;
        }
      }
      final int y = pixelIndex / ImageTile.WIDTH;
      final int x = pixelIndex % ImageTile.WIDTH;
      paletteIndices[y][x] = subPalette.paletteIndexOf(subPaletteIndex);
    }
    return paletteIndices;
  }

  private PixelPackingDecoder() {
  }
}
