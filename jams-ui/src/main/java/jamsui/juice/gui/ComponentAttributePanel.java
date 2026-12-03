/*
 * ComponentAttributePanel.java
 * Created on 28. September 2007, 22:38
 *
 * This file is part of JAMS
 * Copyright (C) FSU Jena
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 3
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, see <http://www.gnu.org/licenses/>.
 *
 */
package jamsui.juice.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.awt.event.ItemListener;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.BorderFactory;
import javax.swing.JToggleButton;
import javax.swing.UIManager;
import javax.swing.event.ListSelectionListener;
import jams.gui.tools.GUIHelper;
import jams.gui.input.InputComponent;
import jams.gui.input.InputComponentFactory;
import jams.JAMS;
import jams.JAMSException;
import jams.JAMSLogging;
import jams.data.DefaultDataFactory;
import jams.gui.input.*;
import jams.meta.ComponentDescriptor;
import jams.meta.ComponentField;
import jams.meta.ContextAttribute;
import jams.meta.ContextDescriptor;
import jams.tools.StringTools;
import jamsui.juice.JUICE;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ItemEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.StringTokenizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.DefaultListCellRenderer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.util.logging.Logger;
import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.text.Position;

/**
 *
 * @author Sven Kralisch
 *
 * This panel provides GUI components for editing a component's attributes
 * connections
 */
public class ComponentAttributePanel extends JPanel {

    private JComboBox contextCombo;
    private InputComponent valueInput;
    private GridBagLayout infoLayout;
    private JTextField localNameText, linkText;
    private JTextPane descriptionText;
    private JButton customAttributeButton;
    private JPanel listPanel, infoPanel, valuePanel;
    private Class type;
    private JList attributeList;
    private JToggleButton linkButton, setButton;
    private ComponentField field;
    private ActionListener linkButtonListener, setButtonListener;
    private ItemListener contextComboListener;
    private ListSelectionListener attributeListListener;
    private ComponentDescriptor component;
    private boolean adjusting = false;
    private JTextField filterText;
    private int fieldHeight;
    private List<String> allAttributeNames = new ArrayList<String>();

    public ComponentAttributePanel() {

        JAMSLogging.registerLogger(JAMSLogging.LogOption.CollectAndShow,
                Logger.getLogger(this.getClass().getName()));

        this.setLayout(new BorderLayout());

        listPanel = new JPanel();
        listPanel.setLayout(new BorderLayout());
        listPanel.setPreferredSize(new Dimension(220, 0));

        infoPanel = new JPanel();
        infoLayout = new GridBagLayout();
//        infoPanel.setBackground(Color.green);
        infoPanel.setLayout(infoLayout);

        JPanel detailPanel = new JPanel();
        detailPanel.setLayout(new BorderLayout());
        detailPanel.setBackground(Color.blue);

        this.add(infoPanel, BorderLayout.CENTER);
        this.add(listPanel, BorderLayout.EAST);

//        GUIHelper.addGBComponent(infoPanel, infoLayout, new JLabel(JAMS.i18n("Component:")), 0, 0, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.NORTHWEST);
        GUIHelper.addGBComponent(infoPanel, infoLayout, new JLabel(JAMS.i18n("Local_name:")), 0, 10, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.WEST);
        GUIHelper.addGBComponent(infoPanel, infoLayout, new JLabel(JAMS.i18n("Link:")), 0, 15, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.WEST);
        GUIHelper.addGBComponent(infoPanel, infoLayout, new JLabel(JAMS.i18n("Value:")), 0, 20, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.WEST);
        GUIHelper.addGBComponent(infoPanel, infoLayout, new JLabel(JAMS.i18n("Info:")), 0, 12, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.NORTHWEST);

        localNameText = new JTextField();
        localNameText.setEditable(false);
        localNameText.setBorder(BorderFactory.createEtchedBorder());
        GUIHelper.addGBComponent(infoPanel, infoLayout, localNameText, 1, 10, 1, 1, 1, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER);

        linkText = new JTextField();
        linkText.setEditable(false);
        // same border as the value input, Aqua draws its own border of a
        // read only field lower than the field
        linkText.setBorder(BorderFactory.createEtchedBorder());
        linkText.setPreferredSize(new Dimension(320, linkText.getPreferredSize().height));
        GUIHelper.addGBComponent(infoPanel, infoLayout, linkText, 1, 15, 1, 1, 1, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER);

        linkButton = new JToggleButton("LINK");
        linkButton.setMargin(new Insets(1, 1, 1, 1));
        linkButton.setFocusable(false);
        styleToggleButton(linkButton);

        GUIHelper.addGBComponent(infoPanel, infoLayout, linkButton, 2, 15, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.CENTER);

        valuePanel = new JPanel();
//        valuePanel.setBackground(Color.yellow);
        valuePanel.setLayout(new BorderLayout());

        GUIHelper.addGBComponent(infoPanel, infoLayout, valuePanel, 1, 20, 1, 1, 1, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER);

        setButton = new JToggleButton("SET");
        setButton.setMargin(new Insets(1, 1, 1, 1));
        setButton.setFocusable(false);
        styleToggleButton(setButton);
        // same size for both buttons
        Dimension buttonSize = new Dimension(
                Math.max(linkButton.getPreferredSize().width, setButton.getPreferredSize().width),
                Math.max(linkButton.getPreferredSize().height, setButton.getPreferredSize().height));
        if (isAqua()) {
            // flatter than the Aqua default, fields follow the buttons
            buttonSize.height = Math.min(buttonSize.height, AQUA_BUTTON_HEIGHT);
        }
        linkButton.setPreferredSize(buttonSize);
        setButton.setPreferredSize(buttonSize);
        linkButton.setMinimumSize(buttonSize);
        setButton.setMinimumSize(buttonSize);
        // under Aqua the text fields as high as the buttons next to them,
        // their preferred size includes 2 pixels more for the focus ring
        fieldHeight = isAqua() ? buttonSize.height - 2 : linkText.getPreferredSize().height;
        linkText.setPreferredSize(new Dimension(320, fieldHeight));
        linkText.setMinimumSize(new Dimension(100, fieldHeight));
        localNameText.setPreferredSize(new Dimension(320, fieldHeight));
        localNameText.setMinimumSize(new Dimension(100, fieldHeight));

        GUIHelper.addGBComponent(infoPanel, infoLayout, setButton, 2, 20, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.CENTER);

        descriptionText = new JTextPane();
        descriptionText.setContentType("text/plain");
        descriptionText.setEditable(false);
        descriptionText.setBackground(localNameText.getBackground());
        JScrollPane scroll = new JScrollPane(descriptionText);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(320, 72));
        scroll.setMinimumSize(new Dimension(100, 40));
        GUIHelper.addGBComponent(infoPanel, infoLayout, scroll, 1, 12, 1, 1, 1, 0, GridBagConstraints.BOTH, GridBagConstraints.NORTHWEST);
        // keeps the rows at the top, the list on the right gets the height
        GUIHelper.addGBComponent(infoPanel, infoLayout, new JPanel(), 0, 30, 3, 1, 0, 1, GridBagConstraints.BOTH, GridBagConstraints.NORTHWEST);

        contextCombo = new JComboBox();

        customAttributeButton = new JButton("+");
        customAttributeButton.setToolTipText(JAMS.i18n("Custom_Attribute"));
        customAttributeButton.setMargin(new Insets(0, 0, 0, 0));
        customAttributeButton.setFocusable(false);
        // small square button, Aqua otherwise uses a wide push button
        customAttributeButton.putClientProperty("JButton.buttonType", "square");
        customAttributeButton.setPreferredSize(new Dimension(32, contextCombo.getPreferredSize().height));
        customAttributeButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    ContextDescriptor context = (ContextDescriptor) contextCombo.getSelectedItem();
                    String name = GUIHelper.showInputDlg(JUICE.getJuiceFrame(), JAMS.i18n("Custom_Attribute"), null);
                    if (name == null) {
                        return;
                    }
                    if (type.isArray()) {
                        context.addDynamicAttribute(name, DefaultDataFactory.getDataFactory().getBelongingInterface(type.getComponentType()));
                    } else {
                        context.addDynamicAttribute(name, DefaultDataFactory.getDataFactory().getBelongingInterface(type));
                    }
                    filterText.setText("");
                    updateRepository();
                    updateAttributeLinkGUI();
                    if (attributeList.getModel().getSize() > 0) {
                        int listIndex = attributeList.getNextMatch(name, 0, Position.Bias.Forward);
                        attributeList.scrollRectToVisible(attributeList.getCellBounds(listIndex, listIndex));
                    }
                } catch (JAMSException ex) {
                    Logger.getLogger(ComponentAttributePanel.class.getName()).warning(ex.getHeader() + "\n" + ex.getMessage());
                }
            }
        });

        filterText = new JTextField();
        filterText.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyFilter();
            }
        });

        // context selection with the button for a new attribute next to it,
        // filter field below
        JPanel listHeader = new JPanel();
        GridBagLayout headerLayout = new GridBagLayout();
        listHeader.setLayout(headerLayout);
        GUIHelper.addGBComponent(listHeader, headerLayout, contextCombo, 0, 0, 2, 1, 1, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST);
        GUIHelper.addGBComponent(listHeader, headerLayout, customAttributeButton, 2, 0, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.EAST);
        GUIHelper.addGBComponent(listHeader, headerLayout, new JLabel(JAMS.i18n("FILTER:")), 0, 1, 1, 1, 0, 0, GridBagConstraints.NONE, GridBagConstraints.WEST);
        GUIHelper.addGBComponent(listHeader, headerLayout, filterText, 1, 1, 2, 1, 1, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST);
        listPanel.add(listHeader, BorderLayout.NORTH);

        attributeList = new JList();
        // attributes the field is linked to are shown in bold
        attributeList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (getLinkedNames().contains(String.valueOf(value))) {
                    c.setFont(c.getFont().deriveFont(Font.BOLD));
                }
                return c;
            }
        });
        JScrollPane listScroll = new JScrollPane(attributeList);

        listPanel.add(listScroll, BorderLayout.CENTER);

        createListeners();
        addListeners();

        cleanup();

    }

    private static final int AQUA_BUTTON_HEIGHT = 26;

    private static boolean isAqua() {
        return "Aqua".equals(UIManager.getLookAndFeel().getID());
    }

    // Aqua draws the small fixed size button clipped and pale, its bevel
    // style shows the selected state in blue, with white text
    private static void styleToggleButton(final JToggleButton button) {
        if (isAqua()) {
            button.putClientProperty("JButton.buttonType", "bevel");
            final Color defaultForeground = button.getForeground();
            button.addItemListener(new ItemListener() {
                @Override
                public void itemStateChanged(ItemEvent e) {
                    button.setForeground(button.isSelected() ? Color.WHITE : defaultForeground);
                }
            });
        } else {
            button.setPreferredSize(new Dimension(40, 20));
        }
    }

    @SuppressWarnings("deprecation")
    private void setAttributeLink() {

        if (adjusting) {
            return;
        }

        String attributeString = "";
        Object[] values = attributeList.getSelectedValues();
        if (values.length > 0) {
            for (Object o : values) {
                attributeString += ";" + o;
            }
            attributeString = attributeString.substring(1);
        }

        ContextDescriptor context = (ContextDescriptor) contextCombo.getSelectedItem();

        if (!attributeString.equals("") && context != null) {
            linkButton.setEnabled(true);
        } else {
            linkButton.setEnabled(false);
        }

        if (linkButton.isSelected() && !attributeString.equals("") && (context != null)) {
            try {
                //@TODO: proper handling
                field.linkToAttribute(context, attributeString);
            } catch (JAMSException ex) {
                Logger.getLogger(ComponentAttributePanel.class.getName()).warning(ex.getHeader() + "\n" + ex.getMessage());
            }
            linkText.setText(field.getContext() + "." + field.getAttribute());
//            tableModel.setValueAt(field.getContext() + "." + field.getAttribute(), selectedRow, 3);
        }

        if (!linkButton.isSelected()) {
            field.unlinkFromAttribute();
            linkText.setText("");
//            tableModel.setValueAt("", selectedRow, 3);
        }

        attributeList.repaint();
        this.component.setChanged();
        this.component.notifyObservers(field);

    }

    private void setAttributeValue(boolean setButtonPressed) {

        if (adjusting) {
            return;
        }

//        if (valueInput.getValue().equals("")) {
//            setButton.setSelected(false);
//            return;
//        }
        if (setButton.isSelected()) {
            if (!valueInput.verify()) {

                if (setButtonPressed) {
                    GUIHelper.showErrorDlg(JUICE.getJuiceFrame(), JAMS.i18n("Invalid_value!"), null);
                }
                return;
            }
            //valueInput.getComponent().setEnabled(false);
            field.setValue(valueInput.getValue());
        } else {
            //valueInput.getComponent().setEnabled(true);
            field.setValue(null);
        }
//        tableModel.setValueAt(field.getValue(), selectedRow, 4);

        this.component.setChanged();
        this.component.notifyObservers(field);

    }

    private void updateAttributeLinkGUI() {

        //adjust context input components according to context attributes
        if (field.getContextAttributes().isEmpty()) {
            linkButton.setSelected(false);
            linkText.setText("");

            if (contextCombo.getItemCount() > 0) {
                contextCombo.setSelectedIndex(0);
            }
            //contextCombo.setSelectedItem(null);
            attributeList.setSelectedValue(null, true);
        } else {
            linkButton.setSelected(true);
            linkText.setText(field.getContext() + "." + field.getAttribute());
            contextCombo.setSelectedItem(field.getContext());

            if (type.isArray()) {

                String[] values = field.getAttribute().split(";");
                ArrayList<String> valueList = new ArrayList<String>();
                for (String value : values) {
                    valueList.add(value);
                }

                int indices[] = new int[values.length];
                int c = 0;

                for (int i = 0; i < attributeList.getModel().getSize(); i++) {
                    String value = (String) attributeList.getModel().getElementAt(i);
                    if (valueList.contains(value)) {
                        indices[c++] = i;
                    }
                }

                attributeList.setSelectedIndices(indices);

//                for (String value : values) {
//                    attributeList.setSelectedValue(value, true);
//                }
            } else {
                // @todo: should stay empty if attribute not provided by some 
                // context -- workaround for errorneous model files

                attributeList.setSelectedValue(field.getAttribute().toString(), true);
            }
        }

        //adjust var input components according to var values
        if (StringTools.isEmptyString(field.getValue())) {
            setButton.setSelected(false);
            //valueInput.getComponent().setEnabled(true);
        } else {
            setButton.setSelected(true);
            //valueInput.getComponent().setEnabled(false);
        }
        valueInput.setValue(field.getValue());

        if (attributeList.isSelectionEmpty()) {
            linkButton.setEnabled(false);
        } else {
            linkButton.setEnabled(true);
        }
    }

    @SuppressWarnings("unchecked")
    public void update(ComponentDescriptor component, ComponentField var, ComponentDescriptor ancestorArray[]) {

        adjusting = true;

        this.field = var;
        this.type = var.getType();
        filterText.setText("");

        this.component = component;

        //set component's and var's name
        localNameText.setText(var.getName());
//        compNameText.setText(component.getInstanceName());

        descriptionText.setText(var.getDescription());
        descriptionText.setCaretPosition(0);

        //fill the context combo box
        this.contextCombo.setModel(new DefaultComboBoxModel(ancestorArray));
        updateRepository();

        //enable field for custom attribute name if !READ_ACCESS        
        if ((var.getAccessType() == ComponentField.READ_ACCESS) && !type.isArray()) {
            // @todo: this should be disabled since some other context must
            // provide this attribute -- workaround for incomplete attributes list
            customAttributeButton.setEnabled(true);
        } else {
            customAttributeButton.setEnabled(true);
        }

        //remove existing input component if necessary
        if (valueInput != null) {
            valuePanel.remove(valueInput.getComponent());
        }

        //create value input component
        valueInput = InputComponentFactory.createInputComponent(var.getType(), true);
        // single line inputs as high as the link field
        Dimension inputSize = valueInput.getComponent().getPreferredSize();
        if (inputSize.height < fieldHeight) {
            valueInput.getComponent().setPreferredSize(new Dimension(inputSize.width, fieldHeight));
            valueInput.getComponent().setMinimumSize(new Dimension(Math.min(inputSize.width, 100), fieldHeight));
        }
        valuePanel.add(valueInput.getComponent(), BorderLayout.NORTH);
        valuePanel.updateUI();

        //enable set-value-button (disabled, when no var is displayed)
        setButton.setEnabled(true);

        //init gui according to the component's settings
        updateAttributeLinkGUI();

        valueInput.addValueChangeListener(new ValueChangeListener() {
            @Override
            public void valueChanged() {
                setAttributeValue(false);
            }
        });

        adjusting = false;
    }

    @SuppressWarnings("unchecked")
    private void updateRepository() {

        ContextDescriptor context = (ContextDescriptor) contextCombo.getSelectedItem();

        if (context == null) {
            return;
        }

        ArrayList<ContextAttribute> attributes = new ArrayList<ContextAttribute>();

        for (ContextAttribute attribute : context.getAttributes(type).values()) {
            attributes.add(attribute);
        }
        Collections.sort(attributes, new Comparator<ContextAttribute>() {
            @Override
            public int compare(ContextAttribute a1, ContextAttribute a2) {
                return a1.toString().compareTo(a2.toString());
            }
        });

        if (type.isArray()) {
            //attributes.addAll(repo.getUniqueAttributesByType(type.getComponentType()));
        }

        allAttributeNames = new ArrayList<String>();
        if (attributes != null) {

            //sort the list
            Collections.sort(attributes, new Comparator<ContextAttribute>() {
                @Override
                public int compare(ContextAttribute a1, ContextAttribute a2) {
                    return a1.toString().compareTo(a2.toString());
                }
            });

            //add all elements to the list model
            for (int i = 0; i < attributes.size(); i++) {

                String attributeName = attributes.get(i).toString();

                if (false && attributeName.contains(";")) {
                    StringTokenizer tok = new StringTokenizer(attributeName, ";");
                    while (tok.hasMoreTokens()) {
                        allAttributeNames.add(tok.nextToken());
                    }
                } else {
                    allAttributeNames.add(attributeName);
                }

            }
        }

        if (type.isArray()) {
            attributeList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            attributeList.setEnabled(true);
        } else {
            attributeList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            attributeList.setEnabled(true);
        }

        DefaultListModel lModel = new DefaultListModel();
        for (String name : allAttributeNames) {
            lModel.addElement(name);
        }
        attributeList.setModel(lModel);
        if (!filterText.getText().isEmpty()) {
            applyFilter();
        }
    }

    /**
     * Names of the attributes of the selected context the field is linked to.
     */
    private Set<String> getLinkedNames() {
        Set<String> names = new HashSet<String>();
        if (field == null || field.getContextAttributes().isEmpty()
                || contextCombo.getSelectedItem() == null
                || !contextCombo.getSelectedItem().equals(field.getContext())) {
            return names;
        }
        names.addAll(Arrays.asList(field.getAttribute().split(";")));
        return names;
    }

    /**
     * Shows the attributes that contain the filter text. Linked attributes are
     * always shown, so that the link is not changed by filtering.
     */
    @SuppressWarnings("unchecked")
    private void applyFilter() {
        String filter = filterText.getText().trim().toLowerCase();
        Set<String> linked = getLinkedNames();
        DefaultListModel lModel = new DefaultListModel();
        List<Integer> selection = new ArrayList<Integer>();
        for (String name : allAttributeNames) {
            if (name.toLowerCase().contains(filter) || linked.contains(name)) {
                if (linked.contains(name)) {
                    selection.add(lModel.getSize());
                }
                lModel.addElement(name);
            }
        }
        boolean oldAdjusting = adjusting;
        adjusting = true;
        attributeList.setModel(lModel);
        int indices[] = new int[selection.size()];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = selection.get(i);
        }
        attributeList.setSelectedIndices(indices);
        adjusting = oldAdjusting;
    }

    @SuppressWarnings("unchecked")
    public void cleanup() {

        adjusting = true;

        contextCombo.setModel(new DefaultComboBoxModel());
        allAttributeNames = new ArrayList<String>();
        filterText.setText("");
        attributeList.setModel(new DefaultListModel());
        localNameText.setText(null);
        descriptionText.setText(null);
//        compNameText.setText(null);
        linkText.setText(null);
        if (valueInput != null) {
            valuePanel.remove(valueInput.getComponent());
            valuePanel.updateUI();
        }

        linkButton.setSelected(false);
        linkButton.setEnabled(false);
        setButton.setSelected(false);
        setButton.setEnabled(false);
        customAttributeButton.setEnabled(false);

        adjusting = false;
    }

    private void createListeners() {

        linkButtonListener = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                setAttributeLink();
            }
        };

        setButtonListener = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                setAttributeValue(true);
            }
        };

        contextComboListener = new ItemListener() {
            @Override
            public void itemStateChanged(ItemEvent e) {
                if (e.getStateChange() == ItemEvent.SELECTED) {
                    updateRepository();
                }
            }
        };

        attributeListListener = new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {

                if (!e.getValueIsAdjusting()) {
                    setAttributeLink();
                }
            }
        };
    }

    private void removeListeners_() {
        linkButton.removeActionListener(linkButtonListener);
        setButton.removeActionListener(setButtonListener);
        contextCombo.removeItemListener(contextComboListener);
        attributeList.removeListSelectionListener(attributeListListener);
    }

    private void addListeners() {
        linkButton.addActionListener(linkButtonListener);
        setButton.addActionListener(setButtonListener);
        contextCombo.addItemListener(contextComboListener);
        attributeList.addListSelectionListener(attributeListListener);

    }
}
