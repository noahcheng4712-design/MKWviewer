import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class RKGParser {

    public static List<InputFrame> parse(File file) throws IOException {
        List<InputFrame> frames = new ArrayList<>();

        // 1. Read all bytes from the file
        byte[] rawData = Files.readAllBytes(file.toPath());

        if (rawData.length <= 0x88) {
            throw new IOException("File is too small to be a valid MKWii RKG ghost.");
        }

        // 2. Identify if the file is compressed or uncompressed
        // In MKWii RKG files, if it's compressed, the 4 bytes at 0x88 are the length
        // of the compressed data, followed by the 'Yaz0' or 'Yaz1' magic word at 0x8C.
        boolean isCompressed = false;
        if (rawData.length >= 0x8C + 4) {
            // Check for 'Y' 'a' 'z' at offset 140 (0x8C)
            if (rawData[0x8C] == 0x59 && rawData[0x8C + 1] == 0x61 && rawData[0x8C + 2] == 0x7A) {
                isCompressed = true;
            }
        }

        byte[] uncompressedData;

        if (isCompressed) {
            // Extract from 0x8C (skipping the 136 byte header AND the 4-byte compressed length)
            byte[] compressedInputs = new byte[rawData.length - 0x8C];
            System.arraycopy(rawData, 0x8C, compressedInputs, 0, compressedInputs.length);

            uncompressedData = decompressYaz(compressedInputs);
        } else {
            // Uncompressed files have the input data starting directly at 0x88
            uncompressedData = new byte[rawData.length - 0x88];
            System.arraycopy(rawData, 0x88, uncompressedData, 0, uncompressedData.length);
        }

        // 3. Read the uncompressed data stream
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(uncompressedData))) {

            // Read the Block Lengths (how many RLE chunks exist for each type)
            int faceButtonCount = dis.readUnsignedShort();
            int directionCount = dis.readUnsignedShort();
            int trickCount = dis.readUnsignedShort();
            dis.readUnsignedShort(); // 2 bytes of padding to skip

            // Parse the three separate data streams
            List<Integer> faceStates = expandRLE(dis, faceButtonCount);
            List<Integer> dirStates = expandRLE(dis, directionCount);
            List<Integer> trickStates = expandRLE(dis, trickCount);

            // Combine them into single frames
            int totalFrames = faceStates.size();

            for (int i = 0; i < totalFrames; i++) {
                int face = i < faceStates.size() ? faceStates.get(i) : 0;
                int dir = i < dirStates.size() ? dirStates.get(i) : 7; // 7 is usually neutral
                int trick = i < trickStates.size() ? trickStates.get(i) : 0;

                // Decode Face Buttons (A, B/R, L)
                boolean isAccelerating = (face & 0x01) != 0;
                boolean isDrifting = (face & 0x02) != 0;
                boolean isItem = (face & 0x04) != 0;

                // Decode Analog Stick
                // Swapped the bit-shifts: Upper 4 bits are X, Lower 4 bits are Y
                int rawX = (dir >> 4) & 0x0F;
                int rawY = (dir & 0x0F);

                // Convert MKWii's 0-14 range to your UI's -7 to +7 range
                double x = (rawX - 7);
                double y = (rawY - 7);

                // Decode Tricks (1=Up, 2=Down, 3=Left, 4=Right)
                int trickType = (trick & 0x70) >> 4;
                frames.add(new InputFrame(x, y, isAccelerating, isDrifting, isItem, trickType));
            }
        }
        return frames;
    }

    private static List<Integer> expandRLE(DataInputStream dis, int chunkCount) throws IOException {
        List<Integer> expandedList = new ArrayList<>();

        for (int i = 0; i < chunkCount; i++) {
            int state = dis.readUnsignedByte();
            int duration = dis.readUnsignedByte();

            for (int f = 0; f < duration; f++) {
                expandedList.add(state);
            }
        }
        return expandedList;
    }

    /**
     * Decompresses Nintendo Yaz0/Yaz1 encoded data.
     */
    private static byte[] decompressYaz(byte[] src) {
        // Read uncompressed size from header (Bytes 4-7 of Yaz block)
        int uncompressedSize = ((src[4] & 0xFF) << 24) | ((src[5] & 0xFF) << 16) | ((src[6] & 0xFF) << 8) | (src[7] & 0xFF);

        byte[] dst = new byte[uncompressedSize];
        int srcOffset = 16;
        int dstOffset = 0;
        int validBitCount = 0;
        int currCodeByte = 0;

        while (dstOffset < uncompressedSize && srcOffset < src.length) {
            if (validBitCount == 0) {
                currCodeByte = src[srcOffset++] & 0xFF;
                validBitCount = 8;
            }

            if ((currCodeByte & 0x80) != 0) {
                // Direct copy
                dst[dstOffset++] = src[srcOffset++];
            } else {
                // LZ77 decode back-reference
                int byte1 = src[srcOffset++] & 0xFF;
                int byte2 = src[srcOffset++] & 0xFF;

                int dist = ((byte1 & 0x0F) << 8) | byte2;
                int copySource = dstOffset - (dist + 1);

                int numBytes = byte1 >> 4;
                if (numBytes == 0) {
                    numBytes = (src[srcOffset++] & 0xFF) + 0x12;
                } else {
                    numBytes += 2;
                }

                for (int i = 0; i < numBytes; i++) {
                    if (dstOffset >= uncompressedSize) break;
                    dst[dstOffset] = dst[copySource];
                    dstOffset++;
                    copySource++;
                }
            }
            currCodeByte <<= 1;
            validBitCount -= 1;
        }

        return dst;
    }
}