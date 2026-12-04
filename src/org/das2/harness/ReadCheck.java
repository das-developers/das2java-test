package org.das2.harness;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.channels.Channels;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.das2.client.DataSetStreamHandler;
import org.das2.dataset.DataSet;
import org.das2.dataset.TableDataSet;
import org.das2.datum.Datum;
import org.das2.datum.DatumVector;
import org.das2.qds.QDataSet;
import org.das2.stream.PacketDescriptor;
import org.das2.stream.StreamComment;
import org.das2.stream.StreamDescriptor;
import org.das2.stream.StreamException;
import org.das2.stream.StreamHandler;
import org.das2.stream.StreamTool;
import org.das2.util.monitor.NullProgressMonitor;

/**
 * Command line program that reports whether das2java can read each of a set
 * of das streams.  See {@link #HELP} for the full description; that text is
 * the specification.
 */
public class ReadCheck {

	/* Exit values match das_verify from das3py so scripts can treat the two
	 * programs alike. */
	static final int EXIT_OK      = 0;
	static final int EXIT_UNMET   = 5;   /* a stream did not give the expected result */
	static final int EXIT_USAGE   = 13;  /* bad command line or unopenable file */

	static final String HELP =
		"NAME\n" +
		"   ReadCheck - Report whether das2java can read each of a set of das streams\n" +
		"\n" +
		"SYNOPSIS\n" +
		"   java -jar dist/das2java-test.jar [options] FILE [FILE ...]\n" +
		"\n" +
		"DESCRIPTION\n" +
		"   Each FILE is read from start to end with the dasCore stream reader and\n" +
		"   one line is printed per file saying whether the read succeeded.  A read\n" +
		"   succeeds when the reader reaches the end of the stream without throwing.\n" +
		"   All files are attempted; a failure does not stop the run.\n" +
		"\n" +
		"   Use '-' as a FILE to read standard input, so that the output of a das2C\n" +
		"   program can be piped straight in.\n" +
		"\n" +
		"   No schema validation is done.  This program answers \"did das2java read\n" +
		"   it\", not \"is it a legal stream\".\n" +
		"\n" +
		"OPTIONS\n" +
		"   -m MODEL, --model MODEL\n" +
		"         What the reader is asked to build.  One of:\n" +
		"            parse    Headers and packets are parsed and counted, no dataset\n" +
		"            legacy   An org.das2.dataset.DataSet (default)\n" +
		"            qds      A QDataSet\n" +
		"\n" +
		"   -x, --expect-fail\n" +
		"         Invert the test: a FILE passes when the read fails.  For streams\n" +
		"         that are invalid by design.\n" +
		"\n" +
		"   -v, --verbose\n" +
		"         Print the full stack trace for each failed read.\n" +
		"\n" +
		"   -h, --help\n" +
		"         Print this text and exit.\n" +
		"\n" +
		"OUTPUT\n" +
		"   One line per file on standard output, then a summary line:\n" +
		"\n" +
		"      ok    ex04_voyager_pws_sa.d2s   TableDataSet, 1398 records\n" +
		"      FAIL  ex06_cassini_rpws_redef.d2s   StreamException: only one name\n" +
		"            set allowed in stream: mfr != hfr\n" +
		"      17 of 19 streams read\n" +
		"\n" +
		"   The first column is the verdict.  With -x it is 'ok' for a stream that\n" +
		"   was rejected and 'FAIL' for one that was read.\n" +
		"\n" +
		"   Anything das2java itself prints while reading goes to standard error.\n" +
		"\n" +
		"EXIT STATUS\n" +
		"   0    Every file gave the expected result\n" +
		"   5    At least one file did not\n" +
		"   13   Bad command line, or a file could not be opened\n";

	enum Model { PARSE, LEGACY, QDS }

	/** Handler for the "parse" model: proves the framing and headers are
	 * understood without involving either dataset builder, which separates
	 * "the reader can not parse this" from "the reader parsed it but the
	 * dataset model can not hold it". */
	private static class CountingHandler implements StreamHandler {
		int nPktDesc = 0;
		long nPackets = 0;

		@Override public void streamDescriptor(StreamDescriptor sd){ }
		@Override public void packetDescriptor(PacketDescriptor pd){ ++nPktDesc; }
		@Override public void packet(PacketDescriptor pd, Datum xTag, DatumVector[] vectors){ ++nPackets; }
		@Override public void streamClosed(StreamDescriptor sd){ }
		@Override public void streamException(StreamException se){ }
		@Override public void streamComment(StreamComment sc){ }
	}

	/** Read one stream to its end.
	 *
	 * @return A short description of what was built, for the report line
	 * @throws StreamException if das2java rejects the stream
	 */
	static String readOne(InputStream in, Model model) throws StreamException {
		switch(model){
		case PARSE: {
			CountingHandler handler = new CountingHandler();
			StreamTool.readStream(Channels.newChannel(in), handler);
			return String.format(
				"%d packet headers, %d data packets", handler.nPktDesc, handler.nPackets
			);
		}
		case QDS: {
			/* The dasCore handler, not the same-named class in QStream which
			 * reads QStreams and not das2 streams. */
			org.das2.client.QDataSetStreamHandler handler =
				new org.das2.client.QDataSetStreamHandler();
			StreamTool.readStream(Channels.newChannel(in), handler);
			QDataSet ds = handler.getDataSet();
			if(ds == null) return "no dataset, stream had no data packets";
			return String.format("QDataSet rank %d, length %d", ds.rank(), ds.length());
		}
		default: {
			DataSetStreamHandler handler = new DataSetStreamHandler(
				new HashMap<String,Object>(), new NullProgressMonitor()
			);
			StreamTool.readStream(Channels.newChannel(in), handler);
			DataSet ds = handler.getDataSet();
			if(ds == null) return "no dataset, stream had no data packets";
			String sType = (ds instanceof TableDataSet) ? "TableDataSet" : "VectorDataSet";
			return String.format("%s, %d records", sType, ds.getXLength());
		}
		}
	}

	/* Reader messages often run to several lines with a buffer dump after the
	 * first; one line keeps the report to a line per file. */
	private static String firstLine(Throwable ex){
		String sMsg = ex.getMessage();
		if(sMsg == null) return ex.getClass().getSimpleName();
		int i = sMsg.indexOf('\n');
		if(i >= 0) sMsg = sMsg.substring(0, i);
		return ex.getClass().getSimpleName() + ": " + sMsg.trim();
	}

	private static int usageError(String sMsg){
		System.err.println("ReadCheck: " + sMsg);
		System.err.println("Use -h for help.");
		return EXIT_USAGE;
	}

	static int run(String[] args){
		Model model = Model.LEGACY;
		boolean bExpectFail = false;
		boolean bVerbose = false;
		List<String> lFiles = new ArrayList<String>();

		boolean bOptsDone = false;
		for(int i = 0; i < args.length; ++i){
			String sArg = args[i];

			/* A lone '-' is the stdin file, not an option */
			if(bOptsDone || !sArg.startsWith("-") || sArg.equals("-")){
				lFiles.add(sArg);
				continue;
			}
			if(sArg.equals("--")){ bOptsDone = true; continue; }

			if(sArg.equals("-h") || sArg.equals("--help")){
				System.out.print(HELP);
				return EXIT_OK;
			}
			if(sArg.equals("-x") || sArg.equals("--expect-fail")){ bExpectFail = true; continue; }
			if(sArg.equals("-v") || sArg.equals("--verbose")){ bVerbose = true; continue; }

			String sModel = null;
			if(sArg.equals("-m") || sArg.equals("--model")){
				if(++i >= args.length) return usageError("missing value after " + sArg);
				sModel = args[i];
			}
			else if(sArg.startsWith("--model=")){
				sModel = sArg.substring("--model=".length());
			}
			else{
				return usageError("unknown option " + sArg);
			}

			if(sModel.equals("parse")) model = Model.PARSE;
			else if(sModel.equals("legacy")) model = Model.LEGACY;
			else if(sModel.equals("qds")) model = Model.QDS;
			else return usageError("unknown model '" + sModel + "', expected parse, legacy or qds");
		}

		if(lFiles.isEmpty()) return usageError("no input files");

		/* das2java writes diagnostics straight to System.out and System.err in
		 * places.  Keep the report on the real stdout and push everything the
		 * library prints to stderr, so output can be diffed or grepped. */
		PrintStream out = System.out;
		System.setOut(System.err);

		int nMet = 0;        /* files that gave the expected result */
		int nUnopened = 0;

		for(String sFile : lFiles){
			InputStream in;
			if(sFile.equals("-")){
				in = System.in;
			}
			else{
				try{
					in = new FileInputStream(sFile);
				}
				catch(IOException ex){
					out.printf("ERROR %s   %s%n", sFile, firstLine(ex));
					++nUnopened;
					continue;
				}
			}

			String sResult = null;
			Exception failure = null;
			try{
				sResult = readOne(in, model);
			}
			/* RuntimeException too: an NPE or ClassCastException from deep in a
			 * dataset builder is as much "did not read" as a StreamException,
			 * and must not end the run for the files after it. */
			catch(StreamException | RuntimeException ex){
				failure = ex;
			}
			finally{
				if(in != System.in){
					try{ in.close(); } catch(IOException ex){ /* nothing useful to do */ }
				}
			}

			boolean bRead = (failure == null);
			boolean bMet = (bRead != bExpectFail);
			if(bMet) ++nMet;

			String sWhat;
			if(bRead) sWhat = bExpectFail ? "read anyway, " + sResult : sResult;
			else      sWhat = bExpectFail ? "rejected, " + firstLine(failure) : firstLine(failure);

			out.printf("%-5s %s   %s%n", bMet ? "ok" : "FAIL", sFile, sWhat);

			/* On stdout, not stderr, so the trace stays directly under its
			 * report line when both are redirected to one file. */
			if(bVerbose && !bRead) failure.printStackTrace(out);
		}

		int nTried = lFiles.size() - nUnopened;
		out.printf("%d of %d streams %s%n", nMet, nTried, bExpectFail ? "rejected" : "read");
		out.flush();

		if(nUnopened > 0) return EXIT_USAGE;
		return (nMet == nTried) ? EXIT_OK : EXIT_UNMET;
	}

	public static void main(String[] args){
		/* dasCore is a Swing library and some classes reach for AWT when they
		 * load.  Without this the program dies with a HeadlessException or an
		 * X11 connection error when run over ssh or from cron. */
		if(System.getProperty("java.awt.headless") == null)
			System.setProperty("java.awt.headless", "true");

		System.exit(run(args));
	}
}
