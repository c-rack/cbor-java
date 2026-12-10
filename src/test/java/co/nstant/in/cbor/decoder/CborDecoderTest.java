package co.nstant.in.cbor.decoder;

import static org.hamcrest.core.StringContains.containsString;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.junit.Test;

import co.nstant.in.cbor.CborBuilder;
import co.nstant.in.cbor.CborDecoder;
import co.nstant.in.cbor.CborEncoder;
import co.nstant.in.cbor.CborException;
import co.nstant.in.cbor.model.DataItem;
import co.nstant.in.cbor.model.MajorType;
import co.nstant.in.cbor.model.RationalNumber;
import co.nstant.in.cbor.model.Special;
import co.nstant.in.cbor.model.Tag;
import co.nstant.in.cbor.model.UnsignedInteger;

public class CborDecoderTest {

    @Test(expected = CborException.class)
    public void shouldThrowCborException() throws CborException {
        CborDecoder cborDecoder = new CborDecoder(new InputStream() {

            @Override
            public int read() throws IOException {
                throw new IOException();
            }

        });
        cborDecoder.decodeNext();
    }

    @Test(expected = CborException.class)
    public void shouldThrowCborException2() throws CborException {
        CborDecoder cborDecoder = new CborDecoder(new InputStream() {

            @Override
            public int read() throws IOException {
                return (8 << 5); // invalid major type
            }

        });
        cborDecoder.decodeNext();
    }

    @Test
    public void shouldSetAutoDecodeInfinitiveMaps() {
        InputStream inputStream = new ByteArrayInputStream(new byte[] { 0, 1, 2 });
        CborDecoder cborDecoder = new CborDecoder(inputStream);
        assertTrue(cborDecoder.isAutoDecodeInfinitiveMaps());
        cborDecoder.setAutoDecodeInfinitiveMaps(false);
        assertFalse(cborDecoder.isAutoDecodeInfinitiveMaps());
    }

    @Test
    public void shouldSetAutoDecodeRationalNumbers() {
        InputStream inputStream = new ByteArrayInputStream(new byte[] { 0, 1, 2 });
        CborDecoder cborDecoder = new CborDecoder(inputStream);
        assertTrue(cborDecoder.isAutoDecodeRationalNumbers());
        cborDecoder.setAutoDecodeRationalNumbers(false);
        assertFalse(cborDecoder.isAutoDecodeRationalNumbers());
    }

    @Test
    public void shouldSetAutoDecodeLanguageTaggedStrings() {
        InputStream inputStream = new ByteArrayInputStream(new byte[] { 0, 1, 2 });
        CborDecoder cborDecoder = new CborDecoder(inputStream);
        assertTrue(cborDecoder.isAutoDecodeLanguageTaggedStrings());
        cborDecoder.setAutoDecodeLanguageTaggedStrings(false);
        assertFalse(cborDecoder.isAutoDecodeLanguageTaggedStrings());
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnRationalNumberDecode1() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(30).add(true).build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);
        decoder.decode();
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnRationalNumberDecode2() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(30).addArray().add(true).end().build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);
        decoder.decode();
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnRationalNumberDecode3() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(30).addArray().add(true).add(true).end().build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);
        decoder.decode();
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnRationalNumberDecode4() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(30).addArray().add(1).add(true).end().build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);
        decoder.decode();
    }

    @Test
    public void shouldDecodeRationalNumber() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(30).addArray().add(1).add(2).end().build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);
        assertEquals(new RationalNumber(new UnsignedInteger(1), new UnsignedInteger(2)), decoder.decodeNext());
    }

    @Test
    public void shouldDecodeTaggedTags() throws CborException {
        DataItem decoded = CborDecoder.decode(new byte[] { (byte) 0xC1, (byte) 0xC2, 0x02 }).get(0);

        Tag outer = new Tag(1);
        Tag inner = new Tag(2);
        UnsignedInteger expected = new UnsignedInteger(2);
        inner.setTag(outer);
        expected.setTag(inner);

        assertEquals(expected, decoded);
    }

    @Test
    public void shouldDecodeTaggedRationalNumber() throws CborException {
        List<DataItem> items = new CborBuilder().addTag(1).addTag(30).addArray().add(1).add(2).end().build();
        ByteArrayInputStream bais = new ByteArrayInputStream(CborEncoder.encodeToBytes(items));
        CborDecoder decoder = new CborDecoder(bais);

        RationalNumber expected = new RationalNumber(new UnsignedInteger(1), new UnsignedInteger(2));
        expected.getTag().setTag(new Tag(1));
        assertEquals(expected, decoder.decodeNext());
    }

    @Test
    public void shouldThrowOnItemWithForgedLength() throws CborException {
        byte[] maliciousString = new byte[] { 0x7a, (byte) 0x80, 0x00, 0x00, 0x00 };
        try {
            CborDecoder.decode(maliciousString);
            fail("Should have failed the huge allocation");
        } catch (CborException e) {
            assertThat("Exception message", e.getMessage(), containsString("limited to INTMAX"));
        }

        maliciousString = new byte[] { 0x7a, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xfe };
        try {
            CborDecoder.decode(maliciousString);
            fail("Should have failed with unexpected end of stream exception");
        } catch (CborException e) {
            // Preallocation is bounded by the available input, so the forged
            // length no longer triggers an OutOfMemoryError.
        }
        CborDecoder decoder = new CborDecoder(new ByteArrayInputStream(maliciousString));
        decoder.setMaxPreallocationSize(1024);
        try {
            decoder.decode();
            fail("Should have failed with unexpected end of stream exception");
        } catch (CborException e) {
            // Expected with limit
        }
    }

    @Test
    public void shouldNotPreallocateHugeArrayOrMap() throws CborException {
        // An array or map that claims ~2.1 billion items but carries no data must
        // fail with a CborException, not exhaust memory (issue #119).
        byte[] hugeArray = new byte[] { (byte) 0x9a, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff };
        try {
            CborDecoder.decode(hugeArray);
            fail("Should have failed with unexpected end of stream exception");
        } catch (CborException e) {
            // Expected.
        }
        byte[] hugeMap = new byte[] { (byte) 0xba, 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff };
        try {
            CborDecoder.decode(hugeMap);
            fail("Should have failed with unexpected end of stream exception");
        } catch (CborException e) {
            // Expected.
        }
    }

    // Integers and tags have no indefinite-length form (RFC 8949, section 3.2.4).

    @Test(expected = CborException.class)
    public void shouldThrowOnIndefiniteLengthUnsignedInteger() throws CborException {
        CborDecoder.decode(new byte[] { 0x1f });
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnIndefiniteLengthNegativeInteger() throws CborException {
        CborDecoder.decode(new byte[] { 0x3f });
    }

    @Test(expected = CborException.class)
    public void shouldThrowOnIndefiniteLengthTag() throws CborException {
        CborDecoder.decode(new byte[] { (byte) 0xdf, 0x01 });
    }

    // A tag must be followed by a data item. A break stop code is not one (RFC 8949, appendix F.1).

    @Test
    public void shouldThrowOnTagFollowedByBreak() {
        try {
            CborDecoder.decode(new byte[] { (byte) 0xc1, (byte) 0xff });
            fail("Should have failed with a CborException");
        } catch (CborException e) {
            // Expected.
        }
        // The decoder returns the shared Special.BREAK, so the tag must not end up on it.
        assertFalse(Special.BREAK.hasTag());
        assertArrayEquals(new byte[] { (byte) 0x9f, 0x01, (byte) 0xff },
            CborEncoder.encodeToBytes(new CborBuilder().startArray().add(1).end().build()));
    }
}
