/*
 * Copyright (c) 2026 Aleksi Kangas
 */

package com.github.aleksikangas.qct.core.image.tile.utils;

import com.github.aleksikangas.qct.core.image.tile.ImageTile;
import com.github.aleksikangas.qct.core.image.tile.ImageTileEncodingCandidate;
import com.github.aleksikangas.qct.core.image.tile.huffman.HuffmanEncoder;
import com.github.aleksikangas.qct.core.image.tile.pp.PixelPackingEncoder;
import com.github.aleksikangas.qct.core.image.tile.rle.RleEncoder;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class ImageTileEncodingChooser {
  /**
   * Choose the best encoding algorithm for an {@link ImageTile}, where best = smallest compressed size in bytes.
   *
   * @param imageTile to encode
   * @return the best {@link ImageTileEncodingCandidate}
   */
  public static ImageTileEncodingCandidate chooseEncoding(final ImageTile imageTile) {
    final List<CompletableFuture<ImageTileEncodingCandidate>> candidates = List.of(CompletableFuture.supplyAsync(() -> HuffmanEncoder.Candidate.of(
                                                                                           imageTile)),
                                                                                   CompletableFuture.supplyAsync(() -> PixelPackingEncoder.Candidate.of(
                                                                                           imageTile)),
                                                                                   CompletableFuture.supplyAsync(() -> RleEncoder.Candidate.of(
                                                                                           imageTile)));
    return candidates.stream()
                     .map(CompletableFuture::join)
                     .min(Comparator.comparingInt(ImageTileEncodingCandidate::sizeBytes))
                     .orElseThrow();
  }

  private ImageTileEncodingChooser() {
  }
}
