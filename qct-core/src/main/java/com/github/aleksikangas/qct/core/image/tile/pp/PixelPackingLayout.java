/*
 * Copyright (c) 2026 Aleksi Kangas
 */

package com.github.aleksikangas.qct.core.image.tile.pp;

import com.github.aleksikangas.qct.core.color.Palette;
import com.github.aleksikangas.qct.core.image.tile.ImageTile;
import com.github.aleksikangas.qct.core.image.tile.color.SubPalette;
import com.google.common.base.Preconditions;

import java.util.Objects;

final class PixelPackingLayout {
  static final int BLOCK_SIZE_BYTES = 4;
  static final int BLOCK_SIZE_BITS = BLOCK_SIZE_BYTES * Byte.SIZE;
  static final int MIN_SUB_PALETTE_SIZE = 1;
  static final int MAX_SUB_PALETTE_SIZE = Palette.SIZE;

  static boolean isValidSubPaletteSize(final int subPaletteSize) {
    return subPaletteSize >= MIN_SUB_PALETTE_SIZE && subPaletteSize <= MAX_SUB_PALETTE_SIZE;
  }

  static void validateSubPalette(final SubPalette subPalette) {
    Objects.requireNonNull(subPalette);
    Preconditions.checkArgument(subPalette.encoding() == ImageTile.Encoding.PIXEL_PACKING,
                                "Sub-palette encoding must be PIXEL_PACKING");
    Preconditions.checkArgument(isValidSubPaletteSize(subPalette.size()),
                                "Pixel-packed sub-palette size must be between %s and %s",
                                MIN_SUB_PALETTE_SIZE,
                                MAX_SUB_PALETTE_SIZE);

    final boolean[] seen = new boolean[Palette.SIZE];
    for (final int paletteIndex : subPalette.paletteIndices()) {
      Preconditions.checkArgument(paletteIndex >= 0 && paletteIndex < Palette.SIZE,
                                  "Palette index must be between 0 and %s: %s",
                                  Palette.SIZE - 1,
                                  paletteIndex);
      Preconditions.checkArgument(!seen[paletteIndex], "Duplicate palette index: %s", paletteIndex);
      seen[paletteIndex] = true;
    }
  }

  static int pixelDataByteCount(final SubPalette subPalette) {
    validateSubPalette(subPalette);
    final int bitsPerPixel = subPalette.bitsRequiredToIndex();
    final int pixelsPerBlock = BLOCK_SIZE_BITS / bitsPerPixel;
    final int blockCount = Math.ceilDiv(ImageTile.PIXEL_COUNT, pixelsPerBlock);
    return blockCount * BLOCK_SIZE_BYTES;
  }

  static void validatePixelBytes(final SubPalette subPalette, final int[] pixelBytes) {
    Objects.requireNonNull(pixelBytes);
    final int expectedLength = pixelDataByteCount(subPalette);
    Preconditions.checkArgument(pixelBytes.length == expectedLength,
                                "Expected %s pixel data bytes, got %s",
                                expectedLength,
                                pixelBytes.length);
    for (final int pixelByte : pixelBytes) {
      Preconditions.checkArgument(pixelByte >= 0 && pixelByte <= 0xFF,
                                  "Pixel data byte must be between 0 and 255: %s",
                                  pixelByte);
    }
  }

  private PixelPackingLayout() {
  }
}
