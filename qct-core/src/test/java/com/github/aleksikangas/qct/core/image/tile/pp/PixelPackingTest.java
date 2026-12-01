/*
 * Copyright (c) 2026 Aleksi Kangas
 */

package com.github.aleksikangas.qct.core.image.tile.pp;

import com.github.aleksikangas.qct.core.image.ImageIndex;
import com.github.aleksikangas.qct.core.image.decoder.ImageIndexDecoder;
import com.github.aleksikangas.qct.core.image.encoder.ImageIndexEncoder;
import com.github.aleksikangas.qct.core.image.tile.ImageTile;
import com.github.aleksikangas.qct.core.image.tile.ImageTile.Encoding;
import com.github.aleksikangas.qct.core.image.tile.color.SubPalette;
import com.github.aleksikangas.qct.core.image.tile.decoder.ImageTileDecoder;
import com.github.aleksikangas.qct.core.image.tile.encoder.ImageTileEncoder;
import com.github.aleksikangas.qct.core.image.tile.utils.ImageTileEncodingChooser;
import com.github.aleksikangas.qct.core.meta.*;
import com.github.aleksikangas.qct.core.meta.builder.MetadataBuilder;
import com.github.aleksikangas.qct.core.utils.DirectQctReader;
import com.github.aleksikangas.qct.core.utils.QctReader;
import com.github.aleksikangas.qct.core.utils.QctWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class PixelPackingTest {
  private Path tempFile;
  private FileChannel fileChannel;
  private QctReader qctReader;
  private QctWriter qctWriter;

  @BeforeEach
  void beforeEach() throws IOException {
    tempFile = Files.createTempFile("pixel-packing-tile", ".bin");
    fileChannel = FileChannel.open(tempFile, StandardOpenOption.READ, StandardOpenOption.WRITE);
    qctReader = new DirectQctReader(fileChannel);
    qctWriter = new QctWriter(fileChannel, 0);
  }

  @AfterEach
  void afterEach() throws IOException {
    fileChannel.close();
    Files.deleteIfExists(tempFile);
  }

  @Test
  void matchesSpecificationLayout() {
    final var original = new ImageTile(Encoding.PIXEL_PACKING,
                                       createTileWithValues(10, 20, 30, 40, 50, 60, 70, 10, 20, 30));
    final PixelPackingEncoder.Candidate candidate = PixelPackingEncoder.Candidate.of(original);

    assertArrayEquals(new int[]{ 10, 20, 30, 40, 50, 60, 70 }, candidate.subPalette().paletteIndices());
    assertEquals(1640, candidate.pixelBytes().length);
    assertArrayEquals(new int[]{ 0x88, 0xC6, 0x1A, 0x11 }, Arrays.copyOf(candidate.pixelBytes(), 4));

    candidate.encode(qctWriter, 0);
    assertEquals(249, qctReader.readByte(0));
    assertArrayEquals(candidate.subPalette().paletteIndices(), qctReader.readBytes(1, candidate.subPalette().size()));
    final ImageTile decoded = PixelPackingDecoder.decode(qctReader, 0);
    assertEquals(original, decoded);
  }

  @Test
  void decodesIndependentLiteralVector() {
    final int byteOffset = 23;
    final int[] subPalette = { 3, 11, 27, 55 };
    final int[] packedBytes = new int[1024];
    Arrays.fill(packedBytes, 0xE4);  // Four 2-bit indices per byte: 0, 1, 2, 3.
    qctWriter.writeByte(byteOffset, 252);
    qctWriter.writeBytes(byteOffset + 1, subPalette);
    qctWriter.writeBytes(byteOffset + 1 + subPalette.length, packedBytes);

    final ImageTile decoded = PixelPackingDecoder.decode(qctReader, byteOffset);

    assertEquals(new ImageTile(Encoding.PIXEL_PACKING, createTileWithValues(3, 11, 27, 55)), decoded);
  }

  @ParameterizedTest
  @ValueSource(ints = { 1, 2, 3, 4, 5, 6, 7, 8, 16, 32, 64, 128 })
  void roundTripForEachSupportedBitWidth(final int colourCount) {
    final var original = new ImageTile(Encoding.PIXEL_PACKING, createTileWithColourCount(colourCount));

    PixelPackingEncoder.encode(qctWriter, original, 0);
    final ImageTile decoded = PixelPackingDecoder.decode(qctReader, 0);

    assertEquals(Encoding.PIXEL_PACKING, decoded.encoding());
    assertArrayEquals(original.paletteIndices(), decoded.paletteIndices());
    assertEquals(original, decoded);
  }

  @ParameterizedTest
  @CsvSource({ "1, 512",
               "2, 512",
               "3, 1024",
               "4, 1024",
               "5, 1640",
               "8, 1640",
               "9, 2048",
               "16, 2048",
               "17, 2732",
               "32, 2732",
               "33, 3280",
               "64, 3280",
               "65, 4096",
               "128, 4096" })
  void expectedPixelDataLength(final int colourCount, final int expectedByteCount) {
    final var imageTile = new ImageTile(Encoding.PIXEL_PACKING, createTileWithColourCount(colourCount));

    assertEquals(expectedByteCount, PixelPackingEncoder.Candidate.of(imageTile).pixelBytes().length);
  }

  @Test
  void singleColourPixelCandidateIsAvailableButNotChosen() {
    final var original = new ImageTile(Encoding.PIXEL_PACKING, createTileWithColourCount(1));

    PixelPackingEncoder.encode(qctWriter, original, 0);
    assertEquals(original, PixelPackingDecoder.decode(qctReader, 0));
    assertEquals(Encoding.HUFFMAN_CODING, ImageTileEncodingChooser.chooseEncoding(original).encoding());
  }

  @Test
  void validatesCandidate() {
    final SubPalette validSubPalette = new SubPalette(Encoding.PIXEL_PACKING, new int[]{ 3, 11 });
    final int[] validPixelBytes = new int[512];

    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(new SubPalette(Encoding.RUN_LENGTH_ENCODING,
                                                                        new int[]{ 3, 11 }), validPixelBytes));
    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(new SubPalette(Encoding.PIXEL_PACKING, new int[0]),
                                                         validPixelBytes));
    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(validSubPalette, new int[511]));

    final int[] invalidPixelBytes = Arrays.copyOf(validPixelBytes, validPixelBytes.length);
    invalidPixelBytes[17] = 256;
    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(validSubPalette, invalidPixelBytes));
    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(new SubPalette(Encoding.PIXEL_PACKING, new int[]{ 3, 128 }),
                                                         validPixelBytes));
    assertThrows(IllegalArgumentException.class,
                 () -> new PixelPackingEncoder.Candidate(new SubPalette(Encoding.PIXEL_PACKING, new int[]{ 3, 3 }),
                                                         validPixelBytes));
  }

  @Test
  void automaticEncodingAndInterlacedTileRoundTripAtNonZeroOffset() {
    final var original = new ImageTile(Encoding.PIXEL_PACKING, createTileWithColourCount(4));
    final var offsetWriter = new QctWriter(fileChannel, 37);

    final int byteOffset = ImageTileEncoder.encode(offsetWriter, original);
    final ImageTile decoded = ImageTileDecoder.decode(qctReader, byteOffset);

    assertEquals(37, byteOffset);
    assertEquals(252, qctReader.readByte(byteOffset));
    assertEquals(Encoding.PIXEL_PACKING, decoded.encoding());
    assertEquals(original, decoded);
  }

  @Test
  void imageIndexRoundTripUsesPixelPackingAndFallsBackForSingleColour() {
    final var pixelPackedTile = new ImageTile(Encoding.PIXEL_PACKING, createTileWithColourCount(4));
    final var singleColourTile = new ImageTile(Encoding.HUFFMAN_CODING, createTileWithColourCount(1));
    final var original = new ImageIndex(new ImageTile[][]{ { pixelPackedTile, singleColourTile } });
    final Metadata metadata = createMetadata(2, 1);

    ImageIndexEncoder.encode(qctWriter, original, metadata);
    final int pixelPackedOffset = qctReader.readPointer(ImageIndex.BYTE_OFFSET);
    final int singleColourOffset = qctReader.readPointer(ImageIndex.BYTE_OFFSET + Integer.BYTES);
    final ImageIndex decoded = ImageIndexDecoder.decode(qctReader, metadata);

    assertEquals(252, qctReader.readByte(pixelPackedOffset));
    assertEquals(0, qctReader.readByte(singleColourOffset));
    assertEquals(original, decoded);
  }

  private Metadata createMetadata(final int widthTiles, final int heightTiles) {
    final var extendedData = new ExtendedData("",
                                              new DatumShift(0.0, 0.0),
                                              "",
                                              new LicenseInformation(0, new SerialNumber(new int[32])),
                                              "",
                                              new DigitalMapShop(0, ""));
    return new MetadataBuilder().withWidthTiles(widthTiles)
                                .withHeightTiles(heightTiles)
                                .withOriginalFileCreationTime(Instant.EPOCH)
                                .withExtendedData(extendedData)
                                .withMapOutline(new MapOutline(new MapOutline.Point[0]))
                                .build();
  }

  private int[][] createTileWithValues(final int... values) {
    final var data = new int[ImageTile.HEIGHT][ImageTile.WIDTH];
    int pixelIndex = 0;
    for (int y = 0; y < ImageTile.HEIGHT; ++y) {
      for (int x = 0; x < ImageTile.WIDTH; ++x) {
        data[y][x] = values[pixelIndex++ % values.length];
      }
    }
    return data;
  }

  private int[][] createTileWithColourCount(final int colourCount) {
    final var data = new int[ImageTile.HEIGHT][ImageTile.WIDTH];
    int pixelIndex = 0;
    for (int y = 0; y < ImageTile.HEIGHT; ++y) {
      for (int x = 0; x < ImageTile.WIDTH; ++x) {
        data[y][x] = pixelIndex++ % colourCount;
      }
    }
    return data;
  }
}
