package jamsui.juice.documentation;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import org.w3c.dom.Document;

/**
 * Renders the generated DocBook documentation to PDF. Started by
 * DocumentationWizard in a separate JVM, so the XSLT transformation and
 * Apache FOP always run in a fresh process, independent of the state of the
 * JUICE process.
 *
 * Arguments: DocBook XML file, DocBook FO stylesheet, FO output file, PDF
 * output file
 */
public class DocumentationRenderer {

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            System.err.println("usage: DocumentationRenderer <docbook xml> <docbook fo xsl> <fo output> <pdf output>");
            System.exit(2);
        }
        transform(new File(args[0]), new File(args[1]), new File(args[2]));
        // exits the JVM (status 0 on success, 1 on error)
        org.apache.fop.cli.Main.main(new String[]{"-fo", args[2], "-pdf", args[3]});
    }

    // DocBook XML (with XIncludes resolved) -> XSL-FO
    static void transform(File xml, File xsl, File fo) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setXIncludeAware(true);
        Document doc = dbf.newDocumentBuilder().parse(xml);

        Transformer transformer = TransformerFactory.newInstance().newTransformer(new StreamSource(xsl));
        // no draft watermark: it is fetched from docbook.sourceforge.net for
        // every page sequence
        transformer.setParameter("draft.mode", "no");
        // write via a stream: Xalan 2.6 cannot open a StreamResult given as File
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(fo))) {
            transformer.transform(new DOMSource(doc, xml.toURI().toString()), new StreamResult(out));
        }
    }
}
