package co.nstant.in.cbor.decoder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.List;

import org.junit.Test;

import co.nstant.in.cbor.CborDecoder;
import co.nstant.in.cbor.CborEncoder;
import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.Array;
import co.nstant.in.cbor.model.DataItem;
import co.nstant.in.cbor.model.Special;
import co.nstant.in.cbor.model.SpecialType;
import co.nstant.in.cbor.model.UnsignedInteger;

public class ArrayDecoderTest {
    @Test(expected = CborException.class)
    public void shouldThrowOnIncompleteArray() throws CborException {
        byte[] bytes = new byte[] { (byte) 0x82, 0x01 };
        CborDecoder.decode(bytes);
    }

    @Test(expected = CborException.class)
    public void shouldThrowInIncompleteIndefiniteLengthArray() throws CborException {
        byte[] bytes = new byte[] { (byte) 0x9f, 0x01, 0x02 };
        CborDecoder.decode(bytes);
    }

    @Test
    public void shouldDecodeEmptyIndefiniteLengthArrayAsEmpty() throws CborException {
        // 0x9f = indefinite-length array start, 0xff = break
        byte[] bytes = new byte[] { (byte) 0x9f, (byte) 0xff };
        List<DataItem> decoded = CborDecoder.decode(bytes);
        Array array = (Array) decoded.get(0);
        assertTrue("BREAK must not be decoded as an array element", array.getDataItems().isEmpty());
    }

    @Test
    public void shouldNotIncludeBreakAsElementOfIndefiniteLengthArray() throws CborException {
        // 0x9f 0x01 0x02 0xff = indefinite-length array containing [1, 2]
        byte[] bytes = new byte[] { (byte) 0x9f, 0x01, 0x02, (byte) 0xff };
        List<DataItem> decoded = CborDecoder.decode(bytes);
        Array array = (Array) decoded.get(0);
        assertEquals(2, array.getDataItems().size());
        assertEquals(new UnsignedInteger(1), array.getDataItems().get(0));
        assertEquals(new UnsignedInteger(2), array.getDataItems().get(1));
        for (DataItem item : array.getDataItems()) {
            boolean isBreak = item instanceof Special && ((Special) item).getSpecialType() == SpecialType.BREAK;
            assertTrue("no element of a decoded array should be the BREAK marker", !isBreak);
        }
    }

    @Test
    public void shouldEncodeDecodedIndefiniteLengthArrayToTheSameBytes() throws CborException {
        // The decoded array has no BREAK item, so the encoder must write the closing 0xff itself.
        byte[][] inputs = new byte[][] {
            // [_ 1, 2]
            { (byte) 0x9f, 0x01, 0x02, (byte) 0xff },
            // [1, [_ 2, 3], [4, 5]] (RFC 8949, appendix A)
            { (byte) 0x83, 0x01, (byte) 0x9f, 0x02, 0x03, (byte) 0xff, (byte) 0x82, 0x04, 0x05 },
            // {_ "a": 1, "b": [_ 2, 3]} (RFC 8949, appendix A)
            { (byte) 0xbf, 0x61, 0x61, 0x01, 0x61, 0x62, (byte) 0x9f, 0x02, 0x03, (byte) 0xff, (byte) 0xff } };
        for (byte[] input : inputs) {
            assertArrayEquals(input, CborEncoder.encodeToBytes(CborDecoder.decode(input)));
        }
    }

    // A break only ends an indefinite-length item, it is not an array element (RFC 8949, appendix F.1).

    @Test(expected = CborException.class)
    public void shouldThrowOnBreakInDefiniteLengthArray() throws CborException {
        CborDecoder.decode(new byte[] { (byte) 0x82, 0x01, (byte) 0xff });
    }

    @Test
    public void shouldKeepBreakOfStreamedItemInDefiniteLengthArray() throws CborException {
        // An empty indefinite-length item, then 2. Without auto decoding, the break is a separate item.
        byte[][] inputs = new byte[][] {
            { (byte) 0x82, (byte) 0x9f, (byte) 0xff, 0x02 },
            { (byte) 0x82, (byte) 0xbf, (byte) 0xff, 0x02 },
            { (byte) 0x82, 0x5f, (byte) 0xff, 0x02 },
            { (byte) 0x82, 0x7f, (byte) 0xff, 0x02 } };
        for (int i = 0; i < inputs.length; i++) {
            CborDecoder decoder = new CborDecoder(new ByteArrayInputStream(inputs[i]));
            decoder.setAutoDecodeInfinitiveArrays(i != 0);
            decoder.setAutoDecodeInfinitiveMaps(i != 1);
            decoder.setAutoDecodeInfinitiveByteStrings(i != 2);
            decoder.setAutoDecodeInfinitiveUnicodeStrings(i != 3);
            List<DataItem> decoded = decoder.decode();
            assertEquals(2, decoded.size());
            assertEquals(Special.BREAK, ((Array) decoded.get(0)).getDataItems().get(1));
            assertEquals(new UnsignedInteger(2), decoded.get(1));
        }
    }
}
