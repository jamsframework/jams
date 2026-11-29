/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package jamsui.juice.documentation;

import jams.JAMS;
import jams.JAMSLogging;
import jams.SystemProperties;
import jams.gui.ObserverWorkerDlg;
import jams.gui.WorkerDlg;
import jams.gui.tools.GUIHelper;
import jams.tools.LogTools.ObservableLogHandler;
import jamsui.juice.JUICE;
import jamsui.juice.documentation.DocumentationException.DocumentationExceptionCause;
import java.awt.Frame;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import org.w3c.dom.Document;
import org.apache.commons.io.IOUtils;
import org.apache.fop.apps.FOPException;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.cli.CommandLineOptions;

/**
 *
 * @author chris
 */
public class DocumentationWizard {

    static final Logger log = Logger.getLogger(DocumentationWizard.class.getName());

    final String DOCUMENTATION_DIRECTORY = "/documentation/";

    private static File docBookXSL(String docBookHome) {
        return new File(docBookHome, "docbook/fo/docbook.xsl");
    }

    // Transforms the generated DocBook XML (with XIncludes resolved) into
    // XSL-FO using the DocBook stylesheets and the Java XSLT processor
    private void runXSLTProcessor(String docBookHome, String documentationHome, String outputXML) throws DocumentationException {
        log.fine("running XSLT processor");

        File xsl = docBookXSL(docBookHome);
        if (!xsl.exists()) {
            throw new DocumentationException(DocumentationExceptionCause.docBookXSLNotExisting);
        }

        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            dbf.setXIncludeAware(true);
            File xmlFile = new File(outputXML);
            Document doc = dbf.newDocumentBuilder().parse(xmlFile);

            TransformerFactory tf = TransformerFactory.newInstance();
            Transformer transformer = tf.newTransformer(new StreamSource(xsl));
            // write via a stream: Xalan 2.6 cannot open a StreamResult given as File
            try (OutputStream out = new java.io.BufferedOutputStream(
                    new java.io.FileOutputStream(new File(documentationHome, "tmp.fo")))) {
                transformer.transform(new DOMSource(doc, xmlFile.toURI().toString()), new StreamResult(out));
            }
        } catch (Exception e) {
            log.log(Level.SEVERE, "XSLT processing failed", e);
            throw new DocumentationException(DocumentationExceptionCause.unknownError, e.toString());
        }
    }

    static class MyCommandLineOptions extends CommandLineOptions {

        public FOUserAgent getFOUserAgent() {
            return super.getFOUserAgent();
        }

        public String getOutputFormat() throws FOPException {
            return super.getOutputFormat();
        }
    }

    public static void startFOP(String[] args) throws DocumentationException {
        //System.out.println("static CCL: "
        //    + Thread.currentThread().getContextClassLoader().toString());
        //System.out.println("static CL: " + Fop.class.getClassLoader().toString());
        MyCommandLineOptions options = null;
        FOUserAgent foUserAgent = null;
        OutputStream out = null;

        try {
            options = new MyCommandLineOptions();
            options.parse(args);

            foUserAgent = options.getFOUserAgent();
            String outputFormat = options.getOutputFormat();

            try {
                if (options.getOutputFile() != null) {
                    out = new java.io.BufferedOutputStream(
                            new java.io.FileOutputStream(options.getOutputFile()));
                    foUserAgent.setOutputFile(options.getOutputFile());
                }
                if (!MimeConstants.MIME_XSL_FO.equals(outputFormat)) {
                    options.getInputHandler().renderTo(foUserAgent, outputFormat, out);
                } else {
                    options.getInputHandler().transformTo(out);
                }
            } finally {
                IOUtils.closeQuietly(out);
            }

            // System.exit(0) called to close AWT/SVG-created threads, if any.
            // AWTRenderer closes with window shutdown, so exit() should not
            // be called here
            if (!MimeConstants.MIME_FOP_AWT_PREVIEW.equals(outputFormat)) {

            }
        } catch (Exception e) {
            if (options != null) {
                //options.getLogger().severe("Exception", e);
                System.out.println(e.toString());
            }
            /*if (options.getOutputFile() != null) {
                options.getOutputFile().delete();
            }*/
            throw new DocumentationException(DocumentationExceptionCause.ApacheFOPFailed, e.toString());
        }
    }

    public static void startFOPWithDynamicClasspath(String[] args) throws DocumentationException {
        try {
            URL[] urls = org.apache.fop.cli.Main.getJARList();
            //System.out.println("CCL: "
            //    + Thread.currentThread().getContextClassLoader().toString());
            ClassLoader loader = new java.net.URLClassLoader(urls, null);
            Thread.currentThread().setContextClassLoader(loader);
            Class clazz = Class.forName("org.apache.fop.cli.Main", true, loader);
            //System.out.println("CL: " + clazz.getClassLoader().toString());
            Method mainMethod = clazz.getMethod("startFOP", new Class[]{String[].class});
            mainMethod.invoke(null, new Object[]{args});
        } catch (Exception e) {
            System.err.println("Unable to start FOP:");
            e.printStackTrace();
            throw new DocumentationException(DocumentationExceptionCause.ApacheFOPFailed, e.toString());
        }
    }

    // directory with the DOM event interfaces JEuclid needs but java.xml
    // lacks (created by the jams-starter build), or null if not found
    private static File domPatchDir() {
        try {
            File jar = new File(DocumentationWizard.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File dir = new File(jar.getParentFile(), "patch/java.xml");
            if (dir.isDirectory()) {
                return dir;
            }
        } catch (Exception e) {
            log.log(Level.FINE, "could not locate jams-ui jar", e);
        }
        File dir = new File("lib/patch/java.xml");
        return dir.isDirectory() ? dir.getAbsoluteFile() : null;
    }

    // Runs Apache FOP in a separate JVM: rendering MathML with JEuclid needs
    // DOM event interfaces that can only be added to java.xml at JVM start
    private String runApacheFOP(String inputFile, String outputFile, String optionalLibaries) throws DocumentationException {
        log.fine("running Apache FOP");

        List<String> cmd = new ArrayList<>();
        cmd.add(new File(System.getProperty("java.home"), "bin/java").getAbsolutePath());
        File patchDir = domPatchDir();
        if (patchDir != null) {
            cmd.add("--patch-module");
            cmd.add("java.xml=" + patchDir.getAbsolutePath());
        } else {
            log.warning("DOM patch directory lib/patch/java.xml not found, MathML may fail");
        }
        cmd.add("-Djava.awt.headless=true");
        if (optionalLibaries != null) {
            cmd.add("-Dfop.optional.lib=" + optionalLibaries);
        }
        cmd.add("-cp");
        cmd.add(System.getProperty("java.class.path"));
        cmd.add("org.apache.fop.cli.Main");
        cmd.add("-fo");
        cmd.add(inputFile);
        cmd.add("-pdf");
        cmd.add(outputFile);
        log.finest("FOP command: " + cmd);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        StringBuilder output = new StringBuilder();
        int exitCode;
        try {
            Process process = pb.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    log.fine(line);
                    output.append(line).append('\n');
                }
            }
            exitCode = process.waitFor();
        } catch (IOException | InterruptedException e) {
            throw new DocumentationException(DocumentationExceptionCause.ApacheFOPFailed, e.toString());
        }
        if (exitCode != 0) {
            throw new DocumentationException(DocumentationExceptionCause.ApacheFOPFailed, output.toString());
        }
        return null;
        /*System.setProperty("fop.optional.lib", optionalLibaries);
        try {
            forbidSystemExitCall();
            log(System.getProperty("java.class.path"));
            org.apache.fop.cli.Main.main(new String[]{System.getProperty("java.class.path"), "-fo", inputFile, "-pdf", outputFile});
        } catch (ExitTrappedException t) {            
            JOptionPane.showMessageDialog(null, Bundle.resources.getString("Your_documentation_was_created_successfully."));            
            return; //this means succsess
        } catch (Throwable t) {
            t.printStackTrace();
            throw new DocumentationException(DocumentationExceptionCause.ApacheFOPFailed, t.toString());
        } finally {
            enableSystemExitCall();
        }*/
    }

    DocumentationException innerException = null;

    private void openPDF(final File f) throws DocumentationException {
        log.fine("showing pdf");
        innerException = null;
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    java.awt.Desktop.getDesktop().open(f);
                } catch (Exception ex) {
                    innerException = new DocumentationException(DocumentationExceptionCause.ViewPDFError, ex.toString());
                    return;
                }
            }
        });

        thread.start();

        try {
            thread.isAlive();

        } catch (Exception e) {
            log.fine("opening pdf");
            if (innerException != null) {
                throw innerException;
            }
            try {
                Thread.sleep(300);
            } catch (Exception e2) {
                e2.printStackTrace();
                throw new DocumentationException(DocumentationExceptionCause.unknownError, e2.toString());
            }
        }
    }

    public void runDocumentationProcess(File workspace, Document modelDocument, String docBookHome) throws DocumentationException {
        log.entering(DocumentationWizard.class.toString(), "runDocumentationProcess");
        log.fine("initializing");

        if (workspace == null) {
            throw new DocumentationException(DocumentationExceptionCause.workspaceNull);
        }

        File documentationHome = new File(workspace + DOCUMENTATION_DIRECTORY);
        File documentationOutputDir = new File(documentationHome, "out/");
        String documentationOutputXML = documentationOutputDir + "/" + Bundle.resources.getString("Filename") + ".xml";
        documentationOutputDir.mkdirs();

        log.finest("docbook-home:" + docBookHome);

        if (docBookHome == null) {
            throw new DocumentationException(DocumentationExceptionCause.docBookPathNull);
        }

        if (!docBookXSL(docBookHome).exists()) {
            throw new DocumentationException(DocumentationExceptionCause.docBookXSLNotExisting);
        }

        if (documentationHome == null || !documentationHome.exists()) {
            throw new DocumentationException(DocumentationExceptionCause.documentationPathNull);
        }

        if (modelDocument == null) {
            throw new DocumentationException(DocumentationExceptionCause.docBookPathNull);
        }

        log.finest("working in workspace:" + workspace);

        log.fine("creating documentation");

        DocumentationGenerator generator = new DocumentationGenerator();
        generator.createDocumentation(documentationHome, documentationOutputDir, modelDocument);

        try {

            runXSLTProcessor(docBookHome, documentationOutputDir.getAbsolutePath(), documentationOutputXML);
            runApacheFOP(documentationOutputDir + "/tmp.fo", documentationHome + "/" + Bundle.resources.getString("Filename") + ".pdf", this.properties.getProperty("libs"));

        } catch (Throwable t) {
            log.log(Level.SEVERE, "Error during XLST processing", t);
        } finally {

            // cleanup
//            String[] children = documentationOutputDir.list();
//            for (int i = 0; i < children.length; i++) {
//                new File(documentationOutputDir, children[i]).delete();
//            }
//            documentationOutputDir.delete();
        }

        openPDF(new File(documentationHome, Bundle.resources.getString("Filename") + ".pdf"));

        log.fine("finished");
        log.exiting(DocumentationWizard.class.toString(), "runDocumentationProcess");
    }

    private SystemProperties properties = null;
    private File workspace = null;
    private Document modelDocument = null;
    private final ObservableLogHandler observable
            = new ObservableLogHandler(new Logger[]{
        Logger.getLogger(DocumentationWizard.class.getName()),
        Logger.getLogger(DocumentationGenerator.class.getName())
    });

    public void createDocumentation(Frame parent, Document doc, SystemProperties props, File savePath) {
        properties = props;
        // ok hier gibt es mehrere möglichkeiten
        workspace = savePath.getParentFile();
        modelDocument = doc;

        ObserverWorkerDlg progress = new ObserverWorkerDlg(new WorkerDlg(parent, Bundle.resources.getString("Generating_Documentation")));
        progress.getWorkerDlg().setAlwaysOnTop(true);
        progress.getWorkerDlg().setModal(false);
        observable.deleteObservers();
        observable.addObserver(progress);
        observable.setLogLevel(Level.INFO);

        progress.getWorkerDlg().setInderminate(true);
        progress.getWorkerDlg().setTask(new Runnable() {

            @Override
            public void run() {
                try {
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, log);
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, DocumentationGenerator.log);
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fo.PropertyList"));
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fo.FONode"));
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fonts.FontInfo"));
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.hyphenation.Hyphenator"));
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.layoutmgr.BreakingAlgorithm"));
                    JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.render"));

                    runDocumentationProcess(workspace, modelDocument, properties.getProperty(SystemProperties.DOCBOOK_HOME_PATH));

                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, log);
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, DocumentationGenerator.log);
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fo.PropertyList"));
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fo.FONode"));
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.fonts.FontInfo"));
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.hyphenation.Hyphenator"));
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.layoutmgr.BreakingAlgorithm"));
                    JAMSLogging.unregisterLogger(JAMSLogging.LogOption.CollectAndShow, Logger.getLogger("org.apache.fop.render"));
                } catch (DocumentationException e) {
                    GUIHelper.showErrorDlg(JUICE.getJuiceFrame(), e.toString(), JAMS.i18n("Error"));
                }
            }
        });
        progress.getWorkerDlg().execute();

    }
}
