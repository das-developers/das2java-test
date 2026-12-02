package org.das2.stream;

import java.io.ByteArrayInputStream;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import org.das2.client.DataSetStreamHandler;
import org.das2.dataset.DataSet;
import org.das2.dataset.TableDataSet;
import org.das2.dataset.VectorDataSet;
import org.das2.datum.Units;
import org.das2.util.monitor.NullProgressMonitor;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Baseline for the das3 stream work: pins down what StreamTool.readStream
 * does today so that changes to the reader can be told apart from regressions.
 *
 * Streams are built in memory instead of read from ../das2C/test/streams so
 * the tests run on a checkout that has no das2C sibling.  The package mirrors
 * the code under test, so this file can move to das2java/dasCore/test as is.
 *
 * Only JUnit calls that exist in both 4.5 and 4.13 are used.  NetBeans runs
 * these with its own 4.13 library, but the only JUnit jar inside the
 * sub-module is 4.5 and that is what a command line run without the IDE has.
 */
public class StreamToolReadTest {

	/* 2000-01-01 to 2025-01-01 is 25 years with 7 leap days.  us2000 does not
	 * count leap seconds, so plain day arithmetic is exact. */
	private static final double US2000_AT_2025 = 9132.0 * 86400.0 * 1.0e6;

	/** Frame a das2.2 header packet.
	 *
	 * The six digit length is computed here because a wrong hand-counted
	 * length is the usual way a hand-written test stream goes bad, and the
	 * reader reports it as an XML error far from the real mistake.
	 */
	private static String das2Header(int nPktId, String sXml){
		int nLen = sXml.getBytes(StandardCharsets.US_ASCII).length;
		return String.format("[%02d]%06d%s", nPktId, nLen, sXml);
	}

	/** Frame a das3 XML packet, e.g. tag "Sx" for the stream header. */
	private static String das3Packet(String sTag, String sXml){
		int nLen = sXml.getBytes(StandardCharsets.UTF_8).length;
		return String.format("|%s||%d|%s", sTag, nLen, sXml);
	}

	private static DataSet read(String sStream) throws StreamException {
		DataSetStreamHandler handler = new DataSetStreamHandler(
			new HashMap<String,Object>(), new NullProgressMonitor()
		);
		ByteArrayInputStream in = new ByteArrayInputStream(
			sStream.getBytes(StandardCharsets.UTF_8)
		);
		StreamTool.readStream(Channels.newChannel(in), handler);
		return handler.getDataSet();
	}

	@Test
	public void das22XYStreamReadsAsVectorDataSet() throws Exception {
		/* ascii11 and not ascii10: the field width includes the trailing
		 * separator, so a negative value in %.3e form needs 11 bytes.  With
		 * ascii10 the minus sign is taken as the last byte of the time field
		 * and the value silently reads back positive. */
		String sStream =
			das2Header(0,
				"<stream version=\"2.2\">\n" +
				"  <properties String:title=\"xy baseline\" />\n" +
				"</stream>\n"
			) +
			das2Header(1,
				"<packet>\n" +
				"  <x type=\"time24\" units=\"us2000\"></x>\n" +
				"  <y type=\"ascii11\" name=\"Bmag\" units=\"nT\"></y>\n" +
				"</packet>\n"
			) +
			":01:2025-01-01T00:00:00.000  1.000e+00\n" +
			":01:2025-01-01T00:00:01.000  2.500e+00\n" +
			":01:2025-01-01T00:00:02.000 -3.000e+00\n";

		DataSet ds = read(sStream);

		assertTrue("expected a VectorDataSet", ds instanceof VectorDataSet);
		VectorDataSet vds = (VectorDataSet)ds;

		assertEquals(3, vds.getXLength());
		assertSame(Units.us2000, vds.getXUnits());
		assertEquals("nT", vds.getYUnits().toString());

		assertEquals(US2000_AT_2025,       vds.getXTagDouble(0, Units.us2000), 0.0);
		assertEquals(US2000_AT_2025 + 2e6, vds.getXTagDouble(2, Units.us2000), 0.0);

		assertEquals( 1.0, vds.getDouble(0, vds.getYUnits()), 0.0);
		assertEquals( 2.5, vds.getDouble(1, vds.getYUnits()), 0.0);
		assertEquals(-3.0, vds.getDouble(2, vds.getYUnits()), 0.0);

		assertEquals("xy baseline", vds.getProperty("title"));
	}

	@Test
	public void das22YScanStreamReadsAsTableDataSet() throws Exception {
		String sStream =
			das2Header(0,
				"<stream version=\"2.2\">\n" +
				"  <properties double:zFill=\"-1.0e+31\" title=\"yscan baseline\" />\n" +
				"</stream>\n"
			) +
			das2Header(1,
				"<packet>\n" +
				"  <x type=\"time24\" units=\"us2000\"></x>\n" +
				"  <yscan name=\"amp\" type=\"ascii11\" zUnits=\"V**2 m**-2 Hz**-1\"\n" +
				"         yUnits=\"Hz\" nitems=\"4\" yTags=\"10.0,100.0,1000.0,10000.0\">\n" +
				"  </yscan>\n" +
				"</packet>\n"
			) +
			":01:2013-05-08T00:00:00.000  1.000e+00 -1.000e+00  2.500e+00 -1.000e+31\n" +
			":01:2013-05-08T00:00:16.000  1.024e+03  5.000e-01 -1.236e+03  2.500e+00\n";

		DataSet ds = read(sStream);

		assertTrue("expected a TableDataSet", ds instanceof TableDataSet);
		TableDataSet tds = (TableDataSet)ds;

		assertEquals(2, tds.getXLength());
		assertEquals(1, tds.tableCount());
		assertEquals(4, tds.getYLength(0));
		assertEquals("Hz", tds.getYUnits().toString());
		assertEquals("V**2 m**-2 Hz**-1", tds.getZUnits().toString());

		double[] aTags = {10.0, 100.0, 1000.0, 10000.0};
		for(int j = 0; j < aTags.length; ++j)
			assertEquals(aTags[j], tds.getYTagDouble(0, j, tds.getYUnits()), 0.0);

		Units zUnits = tds.getZUnits();
		assertEquals(    1.0, tds.getDouble(0, 0, zUnits), 0.0);
		assertEquals(   -1.0, tds.getDouble(0, 1, zUnits), 0.0);
		assertEquals( 1024.0, tds.getDouble(1, 0, zUnits), 0.0);
		assertEquals(-1236.0, tds.getDouble(1, 2, zUnits), 0.0);

		/* The reader does not turn fill into NaN.  The raw value comes through
		 * and callers are expected to consult the zFill property. */
		assertEquals(-1.0e31, tds.getDouble(0, 3, zUnits), 0.0);
		assertEquals(-1.0e31, ((Number)tds.getProperty("zFill")).doubleValue(), 0.0);
	}

	/**
	 * Marks the starting line for the das3 work rather than a behavior anyone
	 * wants: today the reader gives up at the first four bytes of das3 framing
	 * ("|Sx|" where it wants "[00]").  Expect this test to fail the day das3
	 * framing is recognized, at which point it should be replaced by tests of
	 * what the reader then produces.
	 */
	@Test(expected = StreamException.class)
	public void das3FramingIsRejected() throws Exception {
		String sStream = das3Packet("Sx",
			"<stream type=\"das-basic-stream\" version=\"3.0\">\n" +
			"  <properties>\n" +
			"    <p name=\"title\">das3 starting line</p>\n" +
			"  </properties>\n" +
			"</stream>\n"
		);
		read(sStream);
	}
}
