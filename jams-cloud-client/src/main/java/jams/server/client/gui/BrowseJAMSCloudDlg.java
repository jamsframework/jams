/*
 * RemoteGUI.java
 * Created on 07.05.2014, 15:28:54
 *
 * This file is part of JAMS
 * Copyright (C) FSU Jena
 *
 * JAMS is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 3
 * of the License, or (at your option) any later version.
 *
 * JAMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with JAMS. If not, see <http://www.gnu.org/licenses/>.
 *
 */
package jams.server.client.gui;

import jams.ErrorCatchingRunnable;
import jams.JAMS;
import jams.JAMSLogging;
import jams.SystemProperties;
import jams.gui.WorkerDlg;
import jams.gui.tools.GUIHelper;
import jams.gui.tools.GUIState;
import jams.server.client.Controller;
import jams.server.client.FileController;
import jams.server.client.JobController;
import jams.server.client.UserController;
import jams.server.client.WorkspaceController;
import jams.server.client.gui.JAMSCloudGraphicalController.JAMSCloudEvents;
import jams.server.client.gui.tree.JAMSServerTreeNodes;
import jams.server.client.gui.tree.JAMSServerTreeNodes.WFANode;
import jams.server.client.gui.tree.JobsTree;
import jams.server.client.gui.tree.WorkspaceTree;
import jams.server.entities.Job;
import jams.server.entities.JobState;
import jams.server.entities.Jobs;
import jams.server.entities.User;
import jams.server.entities.Workspace;
import jams.server.entities.WorkspaceFileAssociation;
import jams.server.entities.Workspaces;
import jams.tools.LogTools.ObservableLogHandler;
import jams.tools.StringTools;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.HeadlessException;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Observable;
import java.util.Observer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.GroupLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.ws.rs.ProcessingException;

/**
 *
 * @author christian
 */
public class BrowseJAMSCloudDlg extends JDialog {

    private static final Logger log = Logger.getLogger(BrowseJAMSCloudDlg.class.getName());

    final String infoLogFile = "info.log";
    final String errorLog = "error.log";
    private Window parent;

    Jobs jobs = null;

    JPanel mainPanel = null;
    JTabbedPane viewPane = new JTabbedPane();
    //JComboBox serverField = new JComboBox();
    WorkspaceTree workspaceTree = new WorkspaceTree();
    JobsTree jobsTree = new JobsTree();

    JFileChooser jfc = new FrontFileChooser();
    JFileChooser wsChooser = new JFileChooser();

    JLabel wsNameLabel = new JLabel("name:");
    JTextField wsName = new JTextField(20);

    JLabel wsCreationDate = new JLabel("created:");
    JTextField wsCreation = new JTextField(10);

    JLabel wsSizeLabel = new JLabel("size:");
    JTextField wsSize = new JTextField(10);

    JLabel jobNameLabel = new JLabel("name:");
    JTextField jobName = new JTextField(20);

    JLabel jobCreationDate = new JLabel("created:");
    JTextField jobCreation = new JTextField(10);

    JLabel jobSizeLabel = new JLabel("size:");
    JTextField jobSize = new JTextField(10);

    JLabel statusLabel = new JLabel("status");

    JAMSCloudGraphicalController connector = null;
    boolean isConnected = false;

    ObservableLogHandler observable = new ObservableLogHandler(new Logger[]{
        Logger.getLogger(Controller.class.getName()),
        Logger.getLogger(FileController.class.getName()),
        Logger.getLogger(WorkspaceController.class.getName()),
        Logger.getLogger(JobController.class.getName()),
        Logger.getLogger(UserController.class.getName())});

    Action deleteJobAction = null,
            killJobAction = null,
            deleteWorkspaceAction = null,
            startWorkspaceAction = null,
            downloadWorkspaceAction = null,
            downloadFileAction = null,
            uploadWorkspaceAction = null,
            showFileProperties = null,
            updateJobAction = null,
            deleteAllJobsAction = null,
            deleteAllWorkspacesAction = null,
            showInfoLogAction = null,
            showErrorLogAction = null,
            refreshAction = null;

    SystemProperties p = null;
    WorkerDlg worker = new WorkerDlg(this, "Request is being processed...");

    Observer myObserver = new Observer() {
        @Override
        public void update(Observable o, Object arg) {
            if (arg == JAMSCloudEvents.CONNECT) {
                connect();
            }
            if (arg == JAMSCloudEvents.DISCONNECT) {
                setVisible(false);
            }
        }
    };

    /**
     *
     * @param w
     * @param p
     */
    public BrowseJAMSCloudDlg(Window w, SystemProperties p) {
        super(w, JAMS.i18n("JAMS-Cloud"));

        this.parent = w;

        JAMSLogging.registerLogger(JAMSLogging.LogOption.Show,
                Logger.getLogger(BrowseJAMSCloudDlg.class.getName()));
        isConnected = false;
        this.p = p;

        connector = JAMSCloudGraphicalController.createInstance(w, p);
        connector.addObserver(myObserver);
    }

    /**
     *
     */
    public void init() {
        initActions();

        mainPanel = new JPanel();
        GroupLayout mainLayout = new GroupLayout(mainPanel);
        mainPanel.setLayout(mainLayout);
        //serverField.setBorder(BorderFactory.createTitledBorder(JAMS.i18n("Server-URL")));       
        JButton uploadWs = new JButton(uploadWorkspaceAction);

        JScrollPane jobsScroller = new JScrollPane(jobsTree);
        jobsScroller.setBorder(BorderFactory.createTitledBorder(JAMS.i18n("Jobs")));

        JScrollPane workspaceTreeScroller = new JScrollPane(workspaceTree);
        workspaceTreeScroller.setBorder(BorderFactory.createTitledBorder(JAMS.i18n("Workspaces")));

        JPanel jobsPanel = new JPanel();
        jobsPanel.setLayout(new BorderLayout());

        JPanel wsPanel = new JPanel();
        wsPanel.setLayout(new BorderLayout());

        JPanel wsInfoPanel = new JPanel();
        GridBagLayout layout = new GridBagLayout();
        wsInfoPanel.setLayout(layout);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0;
        c.gridy = 0;

        Insets insetsNone = new Insets(5, 2, 10, 2);
        Insets insetsSpace = new Insets(5, 5, 10, 0);

        c.insets = insetsNone;
        wsInfoPanel.add(wsNameLabel, c);
        c.gridx++;
        c.insets = insetsNone;
        wsInfoPanel.add(wsName, c);
        c.gridx++;
        c.insets = insetsSpace;
        wsInfoPanel.add(wsCreationDate, c);
        c.gridx++;
        c.insets = insetsNone;
        wsInfoPanel.add(wsCreation, c);
        c.gridx++;
        c.insets = insetsSpace;
        wsInfoPanel.add(wsSizeLabel, c);
        c.gridx++;
        c.insets = insetsNone;
        wsInfoPanel.add(wsSize, c);

        wsName.setEnabled(false);
        wsCreation.setEnabled(false);
        wsSize.setEnabled(false);

        wsPanel.add(workspaceTreeScroller, BorderLayout.CENTER);
        wsPanel.add(uploadWs, BorderLayout.SOUTH);
        wsPanel.add(wsInfoPanel, BorderLayout.NORTH);

        JPanel jobInfoPanel = new JPanel();
        GridBagLayout layout2 = new GridBagLayout();
        jobInfoPanel.setLayout(layout2);

        c.insets = insetsNone;
        jobInfoPanel.add(jobNameLabel, c);
        c.gridx++;
        c.insets = insetsNone;
        jobInfoPanel.add(jobName, c);
        c.gridx++;
        c.insets = insetsSpace;
        jobInfoPanel.add(jobCreationDate, c);
        c.gridx++;
        c.insets = insetsNone;
        jobInfoPanel.add(jobCreation, c);
        c.gridx++;
        c.insets = insetsSpace;
        jobInfoPanel.add(jobSizeLabel, c);
        c.gridx++;
        c.insets = insetsNone;
        jobInfoPanel.add(jobSize, c);

        jobName.setEnabled(false);
        jobCreation.setEnabled(false);
        jobSize.setEnabled(false);

        jobsPanel.add(jobsScroller, BorderLayout.CENTER);
        jobsPanel.add(jobInfoPanel, BorderLayout.NORTH);

        viewPane.addTab(JAMS.i18n("Jobs"), jobsPanel);
        viewPane.addTab(JAMS.i18n("Workspaces"), wsPanel);

        statusLabel.setHorizontalAlignment(SwingConstants.LEFT);

        JSeparator sep1 = new JSeparator(JSeparator.HORIZONTAL);

        mainLayout.setHorizontalGroup(mainLayout.createParallelGroup(GroupLayout.Alignment.CENTER)
                .addComponent(sep1)
                .addGroup(mainLayout.createSequentialGroup()
                        .addGroup(mainLayout.createParallelGroup()
                                .addComponent(viewPane)
                        )
                )
                .addComponent(statusLabel)
        );

        mainLayout.setVerticalGroup(mainLayout.createSequentialGroup()
                .addComponent(sep1, 5, 10, 15)
                .addGroup(mainLayout.createParallelGroup()
                        .addGroup(mainLayout.createSequentialGroup()
                                .addComponent(viewPane)
                        )
                )
                .addComponent(statusLabel)
        );

        //Component comp = SwingUtilities.getRoot(mainPanel);                
        workspaceTree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("empty")));
        jobsTree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("empty")));

        add(mainPanel);
        invalidate();
        pack();

    }

    @Override
    public void setVisible(boolean flag) {
        if (flag) {
            if (connect() == false) {
                return;
            }
            updateViewAction();
        } else {
            disconnect();
        }
        super.setVisible(flag);
    }

    /**
     *
     * @return
     */
    public boolean isConnected() {
        return isConnected;
    }

    /**
     * file chooser whose dialog stays in front while it is open
     */
    private static class FrontFileChooser extends JFileChooser {

        @Override
        protected JDialog createDialog(Component parent) throws HeadlessException {
            JDialog dialog = super.createDialog(parent);
            // on macOS the chooser otherwise opens behind the cloud browser
            dialog.setAlwaysOnTop(true);
            dialog.addWindowListener(new WindowAdapter() {
                @Override
                public void windowOpened(WindowEvent e) {
                    dialog.toFront();
                }
            });
            return dialog;
        }
    }

    private File chooseDownloadFile(String fileName) {
        jfc.setFileSelectionMode(JFileChooser.FILES_ONLY);
        File savePath = GUIState.getSavePath();
        File dir = savePath != null && savePath.getParentFile() != null ? savePath.getParentFile() : jfc.getCurrentDirectory();
        jfc.setCurrentDirectory(dir);
        jfc.setSelectedFile(new File(dir, fileName));
        if (jfc.showSaveDialog(BrowseJAMSCloudDlg.this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File target = jfc.getSelectedFile();
        if (target.exists() && JOptionPane.showConfirmDialog(BrowseJAMSCloudDlg.this,
                target.getName() + " already exists. Overwrite?", "Download",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return null;
        }
        return target;
    }

    private File chooseDownloadDirectory() {
        jfc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        File savePath = GUIState.getSavePath();
        if (savePath != null && savePath.getParentFile() != null) {
            jfc.setCurrentDirectory(savePath.getParentFile());
            try {
                jfc.setSelectedFile(savePath.getParentFile());
            } catch (IndexOutOfBoundsException ex) {
                // Aqua file chooser occasionally fails here, the current directory is enough
            }
        }
        if (jfc.showSaveDialog(BrowseJAMSCloudDlg.this) == JFileChooser.APPROVE_OPTION) {
            return jfc.getSelectedFile();
        }
        return null;
    }

    private void viewStream(WorkspaceFileAssociation wfa) {
        if (!isConnected) {
            return;
        }

        try {
            InputStream is = connector.getClient().files().getFileAsStream(wfa.getFile());
            ViewStreamDlg dlg = new ViewStreamDlg(BrowseJAMSCloudDlg.this, is, wfa.getFileName());
            dlg.setResizable(true);
            GUIHelper.centerOnParent(dlg, true);
            dlg.setVisible(true);
        } catch (IOException ioe) {
            log.log(Level.SEVERE, ioe.toString(), ioe);
        }
    }

    private void viewInfoLog(Job job) {
        WorkspaceFileAssociation wfa = job.getWorkspace().getFile("info.log");
        if (wfa != null) {
            viewStream(wfa);
        } else {
            log.info(JAMS.i18n("Failed_to_show_info_log._The_file_is_not_existing!"));
        }
    }

    private void viewErrorLog(Job job) {
        WorkspaceFileAssociation wfa = job.getWorkspace().getFile("error.log");
        if (wfa != null) {
            viewStream(wfa);
        } else {
            log.info(JAMS.i18n("Failed_to_show_error_log._The_file_is_not_existing!"));
        }
    }

    private void deleteWorkspace(Workspace ws) {
        if (!isConnected) {
            return;
        }
        if (!ws.isReadOnly()) {
            try {
                connector.getClient().workspaces().delete(ws);
                updateData();
            } catch (ProcessingException ioe) {
                log.log(Level.SEVERE, "Unable to delete workspace", ioe);
            }
        } else {
            log.severe(JAMS.i18n("Workspace_with_id:%1_was_not_deleted,_since it_is_read-only!")
                    .replace("%1", Integer.toString(ws.getId())));
        }
    }

    private void deleteJob(Job job) {
        if (!isConnected) {
            return;
        }
        try {
            connector.getClient().jobs().delete(job);
            log.info(JAMS.i18n("Job_deleted!"));
            updateData();
        } catch (ProcessingException ioe) {
            log.log(Level.SEVERE, JAMS.i18n("Failed_to_delete_job!"), ioe);
        }
    }

    private void deleteAllJobs() {
        if (!isConnected) {
            return;
        }
        int result = JOptionPane.showConfirmDialog(this,
                JAMS.i18n("Are_you_sure_to_delete_all_jobs"),
                JAMS.i18n("Please_confirm!"),
                JOptionPane.YES_NO_OPTION);

        if (result == JOptionPane.YES_OPTION) {
            try {
                connector.getClient().jobs().deleteAll();
                log.info(JAMS.i18n("All_jobs_were_deleted"));
                updateData();
            } catch (ProcessingException ioe) {
                log.log(Level.SEVERE, ("Failed_to_delete_jobs!"), ioe);
            }
        }
    }

    private void deleteAllWorkspaces() {
        if (!isConnected) {
            return;
        }
        int result = JOptionPane.showConfirmDialog(this,
                JAMS.i18n("Are_you_sure_to_delete_all_workspaces"),
                JAMS.i18n("Please_confirm!"),
                JOptionPane.YES_NO_OPTION);

        if (result == JOptionPane.YES_OPTION) {
            try {
                connector.getClient().workspaces().deleteAll();
                log.info(JAMS.i18n("All_workspaces_were_deleted"));
                updateData();
            } catch (ProcessingException ioe) {
                log.log(Level.SEVERE, ("Failed_to_delete_workspaces!"), ioe);
            }
        }
    }

    private void killJob(Job job) {
        if (!isConnected) {
            return;
        }
        try {
            connector.getClient().jobs().kill(job);
            log.info(JAMS.i18n("Job_with_id:%1_was_killed!")
                    .replace("%1", Integer.toString(job.getId())));
            updateData();
        } catch (ProcessingException ioe) {
            log.log(Level.SEVERE,
                    JAMS.i18n("Failed_to_kill_job_with_id:%1!")
                    .replace("%1", Integer.toString(job.getId())),
                    ioe);
        }
    }

    private void updateJob(Job job) {
        if (!isConnected) {
            return;
        }
        jobsTree.updateNode(job);
    }

    private void updateViewAction() {
        if (connector == null) {
            return;
        }

        WorkerDlg dlg = new WorkerDlg(parent, JAMS.i18n("Retrieving_data"));
        dlg.setInderminate(true);
        dlg.setTask(new Runnable() {

            @Override
            public void run() {
                updateData();
            }
        });
        dlg.execute();
    }

    private void initActions() {
        abstract class ParameterizedRunnable<T> extends ErrorCatchingRunnable {

            T arg;

            ParameterizedRunnable(T t) {
                this.arg = t;
            }
        }

        deleteJobAction = new AbstractAction(JAMS.i18n("Delete")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    worker.setTask(new ParameterizedRunnable<Job>(job) {

                        @Override
                        public void safeRun() throws Exception {
                            deleteJob(arg);
                        }
                    });
                    worker.execute();
                }
            }
        };

        deleteAllJobsAction = new AbstractAction(JAMS.i18n("Remove_all")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                worker.setTask(new Runnable() {

                    @Override
                    public void run() {
                        deleteAllJobs();
                    }
                });
                worker.execute();
            }
        };

        killJobAction = new AbstractAction(JAMS.i18n("Kill")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    worker.setTask(new ParameterizedRunnable<Job>(job) {
                        @Override
                        public void safeRun() throws Exception {
                            killJob(arg);
                        }
                    });
                    worker.execute();
                }
            }
        };

        updateJobAction = new AbstractAction(JAMS.i18n("Update")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    worker.setTask(new ParameterizedRunnable<Job>(job) {
                        @Override
                        public void safeRun() throws Exception {
                            updateJob(arg);
                        }
                    });
                    worker.execute();
                }
            }
        };

        // Full refresh of workspaces and jobs (also re-registers new server-side
        // output files via /job/find). Wired to the popups and to F5 on the trees.
        refreshAction = new AbstractAction(JAMS.i18n("Refresh")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                updateViewAction();
            }
        };

        showInfoLogAction = new AbstractAction(JAMS.i18n("View_Info_Log")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    viewInfoLog(job);
                }
            }
        };

        showErrorLogAction = new AbstractAction(JAMS.i18n("View_Error_Log")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    viewErrorLog(job);
                }
            }
        };

        startWorkspaceAction = new AbstractAction(JAMS.i18n("Start_Job")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                WorkspaceFileAssociation wfa = getSelectedFile();
                if (wfa != null) {
                    if (wfa.getRole() == WorkspaceFileAssociation.ROLE_MODEL) {
                        worker.setTask(new ParameterizedRunnable<WorkspaceFileAssociation>(wfa) {
                            @Override
                            public void safeRun() throws Exception {
                                startJob(arg.getWorkspace(), arg);
                            }
                        });
                        worker.execute();
                    }
                }
            }
        };

        downloadWorkspaceAction = new AbstractAction(JAMS.i18n("Download")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Workspace ws = null;
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    ws = job.getWorkspace();
                } else {
                    ws = workspaceTree.getSelectedWorkspace();
                }
                if (ws == null) {
                    return;
                }
                // choose the target on the EDT after the popup menu has closed (otherwise
                // macOS puts the chooser behind this dialog), the download runs in its own
                // progress dialog
                Workspace selected = ws;
                SwingUtilities.invokeLater(() -> {
                    File target = chooseDownloadDirectory();
                    if (target != null && connector.downloadWorkspace(selected, target, BrowseJAMSCloudDlg.this)) {
                        log.info(JAMS.i18n("Download_complete"));
                    }
                });
            }
        };

        downloadFileAction = new AbstractAction("Download") {
            @Override
            public void actionPerformed(ActionEvent e) {
                WorkspaceFileAssociation wfa = getSelectedFile();
                if (wfa == null) {
                    return;
                }
                SwingUtilities.invokeLater(() -> {
                    File target = chooseDownloadFile(new File(wfa.getFileName()).getName());
                    if (target != null && connector.downloadFileTo(wfa, target, BrowseJAMSCloudDlg.this)) {
                        log.info(JAMS.i18n("Download_complete"));
                    }
                });
            }
        };

        deleteWorkspaceAction = new AbstractAction(JAMS.i18n("Delete")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                Workspace ws = workspaceTree.getSelectedWorkspace();
                if (ws == null) {
                    return; //should never happen
                }
                worker.setTask(new ParameterizedRunnable<Workspace>(ws) {
                    @Override
                    public void safeRun() throws Exception {
                        deleteWorkspace(arg);
                    }
                });
                worker.execute();

            }
        };

        deleteAllWorkspacesAction = new AbstractAction(JAMS.i18n("Remove_all")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                worker.setTask(new Runnable() {
                    @Override
                    public void run() {
                        deleteAllWorkspaces();
                    }
                });
                worker.execute();
            }
        };

        uploadWorkspaceAction = new AbstractAction(JAMS.i18n("Upload_Workspace")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                UploadWorkspaceDlg dialog = new UploadWorkspaceDlg((Window) null, connector.getClient());
                dialog.setModal(true);
                dialog.setVisible(true);
                if (dialog.getUploadSuccessful()) {
                    updateViewAction();
                }
            }
        };

        showFileProperties = new AbstractAction(JAMS.i18n("Properties")) {
            @Override
            public void actionPerformed(ActionEvent e) {
                WorkspaceFileAssociation wfa = getSelectedFile();
                if (wfa == null) {
                    return;
                }
                FilePropertiesDlg fpDlg = new FilePropertiesDlg((Window) null);
                fpDlg.setFile(wfa);
                fpDlg.addPropertyChangeListener("ROLE", new PropertyChangeListener() {

                    @Override
                    public void propertyChange(PropertyChangeEvent evt) {
                        if (evt.getSource() instanceof WorkspaceFileAssociation) {
                            WorkspaceFileAssociation wfa = (WorkspaceFileAssociation) evt.getSource();
                            int role = (int) evt.getNewValue();
                            wfa.setRole(role);
                            connector.getClient().workspaces()
                                    .attachFile(wfa.getWorkspace(), wfa);
                        }
                    }
                });
                fpDlg.setVisible(true);
            }
        };

        final SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy hh:mm");
        workspaceTree.addTreeSelectionListener(new TreeSelectionListener() {

            @Override
            public void valueChanged(TreeSelectionEvent e) {
                Workspace ws = workspaceTree.getSelectedWorkspace();
                if (ws == null) {
                    JAMSServerTreeNodes.SortedMutableTreeNode node = jobsTree.getSelectedNode();
                    if (node instanceof WFANode) {
                        WFANode wfaNode = (WFANode) node;
                        ws = wfaNode.getWFA().getWorkspace();
                    }
                }
                if (ws != null) {
                    wsName.setText(ws.getName());
                    wsCreation.setText(sdf.format(ws.getCreationDate()));
                    wsSize.setText(StringTools.humanReadableByteCount(
                            ws.getWorkspaceSize(), false));
                }
            }
        }
        );

        jobsTree.addTreeSelectionListener(new TreeSelectionListener() {

            @Override
            public void valueChanged(TreeSelectionEvent e) {
                Job job = jobsTree.getSelectedJob();
                if (job != null) {
                    jobName.setText(job.getWorkspace().getName());
                    if (job.getStartTime() != null) {
                        jobCreation.setText(sdf.format(job.getStartTime()));
                    } else {
                        jobCreation.setText(JAMS.i18n("not_started"));
                    }
                    jobSize.setText(StringTools.humanReadableByteCount(
                            job.getWorkspace().getWorkspaceSize(), false));
                } else {
                    JAMSServerTreeNodes.SortedMutableTreeNode node = jobsTree.getSelectedNode();
                    if (node instanceof WFANode) {
                        WFANode wfaNode = (WFANode) node;
                        //TODO .. 
                    }
                }
            }
        }
        );

        workspaceTree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) {
                    return;
                }

                Object userObject = workspaceTree.getUserObjectAtLocation(e);

                if (userObject instanceof WorkspaceFileAssociation) {
                    WorkspaceFileAssociation wfa = ((WorkspaceFileAssociation) userObject);
                    viewStream(wfa);
                }

            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!jams.gui.tools.GUIHelper.isPopupClick(e)) {
                    return;
                }
                Object userObject = workspaceTree.getUserObjectAtLocation(e);

                JPopupMenu popup = new JPopupMenu();
                popup.add(new JMenuItem(refreshAction));
                if (userObject != null) {
                    popup.addSeparator();
                }
                if (userObject instanceof User) {
                    popup.add(new JMenuItem(deleteAllWorkspacesAction));
                }
                if (userObject instanceof WorkspaceFileAssociation) {
                    WorkspaceFileAssociation wfa = (WorkspaceFileAssociation) userObject;

                    if (wfa.getRole() == WorkspaceFileAssociation.ROLE_MODEL
                            && wfa.getWorkspace() != null
                            && !wfa.getWorkspace().isReadOnly()) {
                        popup.add(new JMenuItem(startWorkspaceAction));
                    }
                    popup.add(new JMenuItem(downloadFileAction));
                    popup.add(new JSeparator());
                    popup.add(new JMenuItem(showFileProperties));
                } else if (userObject instanceof Workspace) {
                    popup.add(new JMenuItem(downloadWorkspaceAction));
                    Workspace ws = ((Workspace) userObject);
                    if (!ws.isReadOnly()) {
                        popup.add(new JMenuItem(deleteWorkspaceAction));
                    }
                }
                popup.show(e.getComponent(), e.getX(), e.getY());
            }

        });

        jobsTree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) {
                    return;
                }
                Object userObject = jobsTree.getUserObjectAtLocation(e);
                if (userObject != null && userObject instanceof WorkspaceFileAssociation) {
                    WorkspaceFileAssociation wfa = ((WorkspaceFileAssociation) userObject);
                    viewStream(wfa);
                }

            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!jams.gui.tools.GUIHelper.isPopupClick(e)) {
                    return;
                }
                Object userObject = jobsTree.getUserObjectAtLocation(e);

                JPopupMenu popup = new JPopupMenu();
                popup.add(new JMenuItem(refreshAction));
                if (userObject != null) {
                    popup.addSeparator();
                }
                if (userObject instanceof User) {
                    popup.add(new JMenuItem(deleteAllJobsAction));
                }
                if (userObject instanceof WorkspaceFileAssociation) {
                    popup.add(new JMenuItem(downloadFileAction));
                    popup.add(new JSeparator());
                    popup.add(new JMenuItem(showFileProperties));
                } else if (userObject instanceof Job) {
                    Job job = (Job) userObject;
                    if (job.getPID() > 0) {
                        popup.add(new JMenuItem(killJobAction));
                    }
                    popup.add(new JMenuItem(downloadWorkspaceAction));
                    popup.add(new JMenuItem(deleteJobAction));
                    popup.add(new JSeparator());
                    popup.add(new JMenuItem(showInfoLogAction));
                    popup.add(new JMenuItem(showErrorLogAction));
                }
                popup.show(e.getComponent(), e.getX(), e.getY());
            }
        });

        // Refresh shortcuts: F5 (standard), plus Cmd+R / Ctrl+R. On macOS F5 is
        // reserved by the OS and never reaches Swing, so the menu-shortcut variant
        // is what actually works there.
        int menuMask = java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        KeyStroke[] refreshKeys = {
            KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0),
            KeyStroke.getKeyStroke(KeyEvent.VK_R, menuMask)
        };
        ActionListener refreshListener = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                updateViewAction();
            }
        };
        for (KeyStroke ks : refreshKeys) {
            this.getRootPane().registerKeyboardAction(
                    refreshListener, ks, JComponent.WHEN_IN_FOCUSED_WINDOW);
            // Bind on the trees too; the focused-window binding does not always
            // fire when a tree holds keyboard focus.
            for (JTree tree : new JTree[]{jobsTree, workspaceTree}) {
                tree.getInputMap(JComponent.WHEN_FOCUSED).put(ks, "jamsCloudRefresh");
                tree.getActionMap().put("jamsCloudRefresh", refreshAction);
            }
        }
    }

    private boolean connect() {
        try {
            if (!connector.isConnected()) {
                isConnected = false;
                if (connector.reconnect() == null) {
                    return false;
                }
                isConnected = true;
            } else {
                isConnected = true;
            }
        } catch (IOException ioe) {
            log.log(Level.SEVERE, ioe.toString(), ioe);
            return false;
        }

        observable.deleteObservers();
        observable.setThreadID(Thread.currentThread().getId());
        observable.addObserver(new Observer() {
            @Override
            public void update(Observable o, Object arg) {
                statusLabel.setText(arg.toString());
            }
        });
//        updateViewAction();
        this.setURL(connector.getServerUrl());
        return true;
    }

    private void setURL(String url) {
        setTitle(JAMS.i18n("JAMS-Cloud") + " [" + url + "] ");
    }

    private void disconnect() {
        if (isConnected) {

        }
    }

    private void startJob(Workspace ws, WorkspaceFileAssociation f) {
        if (connector != null) {
            connector.startJob(ws, f);
        }
    }

    private WorkspaceFileAssociation getSelectedFile() {
        Object o = null;

        if (jobsTree.isShowing()) {
            o = jobsTree.getSelectedNode();
        } else if (workspaceTree.isShowing()) {
            o = workspaceTree.getSelectedNode();
        }
        if (o != null && o instanceof WFANode) {
            return ((WFANode) o).getWFA();
        }
        return null;
    }

    private void updateData() {
        if (!isConnected) {
            return;
        }
        jobs = connector.getClient().jobs().find();

        //refresh states .. 
        for (Job job : jobs.getJobs()) {
            if (job.getPID() > 0) {
                try {
                    if (!connector.getClient().jobs().getState(job).isActive()) {
                        job.setPID(-1);
                    }
                } catch (ProcessingException ioe) {
                    log.log(Level.WARNING, "Unable to retrive state of job with id " + job.getId(), ioe);
                }
            }
        }

        try {
            User user = connector.getClient().getUser();
            Workspaces wsList = connector.getClient().workspaces().findAll(null);
            Jobs jobList = connector.getClient().jobs().find();

            workspaceTree.generateModel(user, wsList);
            jobsTree.generateModel(user, jobList, connector.getClient().jobs());
        } catch (ProcessingException t) {
            log.log(Level.SEVERE, t.getMessage(), t);
        }
    }

    /**
     *
     * @param args
     */
    public static void main(String[] args) {
        BrowseJAMSCloudDlg gui = new BrowseJAMSCloudDlg(null, null);
        gui.init();
        GUIHelper.centerOnScreen(gui, true);
        gui.setVisible(true);
    }
}
