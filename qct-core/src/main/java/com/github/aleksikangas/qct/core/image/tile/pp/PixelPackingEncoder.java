/*
 * Copyright (c) 2026 Aleksi Kangas
 */

package com.github.aleksikangas.qct.core.image.tile.pp;

import com.github.aleksikangas.qct.core.color.Palette;
import com.github.aleksikangas.qct.core.image.tile.ImageTile;
import com.github.aleksikangas.qct.core.image.tile.ImageTileEncodingCandidate;
import com.github.aleksikangas.qct.core.image.tile.color.SubPalette;
import com.github.aleksikangas.qct.core.image.tile.color.encoder.SubPaletteEncoder;
import com.github.aleksikangas.qct.core.utils.QctWriter;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.Objects;

/**
 * Encoder of {@link ImageTile}s using {@link ImageTile.Encoding#PIXEL_PACKING}.
 *
 * @see PixelPackingDecoder
 */
public final class PixelPackingEncoder {
  /**
   * A candidate for {@link ImageTile} encoding.
   *
   * @param subPalette the effective {@link SubPalette}
   * @param pixelBytes packed pixel data bytes
   */
  public record Candidate(SubPalette subPalette,
                          int[] pixelBytes) implements ImageTileEncodingCandidate {
    public Candidate {
      PixelPackingLayout.validateSubPalette(subPalette);
      PixelPackingLayout.validatePixelBytes(subPalette, pixelBytes);
    }

    @Override
    public ImageTile.Encoding encoding() {
      return ImageTile.Encoding.PIXEL_PACKING;
    }

    @Override
    public int sizeBytes() {
      return subPalette.sizeBytes() + pixelBytes.length;
    }

    @Override
    public void encode(final QctWriter qctWriter, final int byteOffset) {
      SubPaletteEncoder.encode(qctWriter, subPalette, byteOffset);
      final int pixelDataOffset = Math.toIntExact(byteOffset + 0x01L + subPalette.size());
      qctWriter.writeBytes(pixelDataOffset, pixelBytes);
    }

    @Override
    public boolean equals(final Object o) {
      if (o == null || getClass() != o.getClass()) return false;
      final Candidate that = (Candidate) o;
      return Objects.deepEquals(pixelBytes, that.pixelBytes) && Objects.equals(subPalette, that.subPalette);
    }

    @Override
    public int hashCode() {
      return Objects.hash(subPalette, Arrays.hashCode(pixelBytes));
    }

    @Nonnull
    @Override
    public String toString() {
      return "Candidate{" + "subPalette=" + subPalette + ", pixelBytes=" + Arrays.toString(pixelBytes) + '}';
    }

    public static Candidate of(final ImageTile imageTile) {
      Objects.requireNonNull(imageTile);
      final SubPalette subPalette = SubPalette.forPixelPacking(imageTile);
      PixelPackingLayout.validateSubPalette(subPalette);
      final int bitsPerPixel = subPalette.bitsRequiredToIndex();
      final int pixelsPerBlock = PixelPackingLayout.BLOCK_SIZE_BITS / bitsPerPixel;
      final int blockCount = Math.ceilDiv(ImageTile.PIXEL_COUNT, pixelsPerBlock);
      final int[] pixelBytes = new int[blockCount * PixelPackingLayout.BLOCK_SIZE_BYTES];
      final int[] subPaletteIndices = subPaletteIndexLookup(subPalette);
      final int[][] paletteIndices = imageTile.paletteIndices();

      for (int pixelIndex = 0; pixelIndex < ImageTile.PIXEL_COUNT; ++pixelIndex) {
        final int y = pixelIndex / ImageTile.WIDTH;
        final int x = pixelIndex % ImageTile.WIDTH;
        final int subPaletteIndex = subPaletteIndices[paletteIndices[y][x]];
        final int firstBitOffset = (pixelIndex / pixelsPerBlock) * PixelPackingLayout.BLOCK_SIZE_BITS +
                                   (pixelIndex % pixelsPerBlock) * bitsPerPixel;
        for (int bit = 0; bit < bitsPerPixel; ++bit) {
          if ((subPaletteIndex & (1 << bit)) != 0) {
            final int bitOffset = firstBitOffset + bit;
            pixelBytes[bitOffset / Byte.SIZE] |= 1 << (bitOffset % Byte.SIZE);
          }
        }
      }
      return new Candidate(subPalette, pixelBytes);
    }
  }

  public static void encode(final QctWriter qctWriter, final ImageTile imageTile, final int byteOffset) {
    Candidate.of(imageTile).encode(qctWriter, byteOffset);
  }

  private static int[] subPaletteIndexLookup(final SubPalette subPalette) {
    final int[] lookup = new int[Palette.SIZE];
    Arrays.fill(lookup, -1);
    for (int subPaletteIndex = 0; subPaletteIndex < subPalette.size(); ++subPaletteIndex) {
      lookup[subPalette.paletteIndexOf(subPaletteIndex)] = subPaletteIndex;
    }
    return lookup;
  }

  private PixelPackingEncoder() {
  }
}
