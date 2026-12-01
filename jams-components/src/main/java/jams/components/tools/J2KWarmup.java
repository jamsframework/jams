/*
 * J2KWarmup.java
 *
 * This file is part of the J2K_iso component collection for JAMS.
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation; either version 3 of the License, or (at your
 * option) any later version.
 */
package jams.components.tools;

import jams.JAMS;
import jams.components.gui.JAMSExecInfo;
import jams.components.io.TSDataStoreReader;
import jams.data.Attribute;
import jams.dataaccess.DataAccessor;
import jams.io.datatracer.DataTracer;
import jams.model.AttributeAccess;
import jams.model.Component;
import jams.model.Context;
import jams.model.JAMSComponent;
import jams.model.JAMSComponentDescription;
import jams.model.JAMSContext;
import jams.model.JAMSGUIComponent;
import jams.model.JAMSVarDescription;
import jams.model.VersionComments;
import jams.components.core.TemporalContext;
import jams.runtime.JAMSRuntime;
import jams.workspace.stores.TSDataStore;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JProgressBar;

/**
 * Warms up the model storages (water and isotopes) by running the first
 * year(s) of the simulation period repeatedly before the actual run starts.
 *
 * Put this component directly BEFORE the temporal context (TimeLoop), after
 * the initialisation contexts. It replaces copying the first year of every
 * input file in front of the record. The inputs, the descriptors and the model
 * time interval stay as they are.
 *
 * What happens in run():
 *
 * 1. The children of the temporal context are run for every time step of the
 *    first blockYears years, warmupYears / blockYears times. The dates are the
 *    real dates of that block, so day of year, radiation etc. are right.
 * 2. Time series readers are rewound before every pass and before the actual
 *    run.
 * 3. Nothing is recorded: output data stores of all contexts in the loop are
 *    detached, and components that only write, plot, score or average over
 *    the run (see skip()) are replaced by an empty placeholder.
 * 4. Everything else keeps its state, which is the point: soil, groundwater,
 *    snow, channel and dam storages, their isotope compositions, and the
 *    internal memory of process components.
 * 5. Run totals are put back to their value from before the warm-up. A run
 *    total is an attribute that an aggregator in the loop adds to and that no
 *    other component in the loop writes. (A daily sum has a resetter in the
 *    loop, so it is not a run total.) Further attributes can be listed in
 *    resetAttributes.
 *
 * The progress bar of JAMSExecInfo shows the warm-up while it is running. In
 * an OPTAS optimisation the warm-up is repeated for every parameter set, and
 * neither the bar nor the log is touched.
 *
 * @author Andrew Watson
 */
@JAMSComponentDescription(
        title = "J2KWarmup",
        author = "Andrew Watson",
        description = "Warms up all storages and their isotope compositions by running the "
        + "first year(s) of the simulation period a number of times before the actual run. "
        + "Place it directly before the temporal context. Nothing is written or plotted "
        + "during the warm-up, run totals are reset afterwards, and input files do not "
        + "need to be extended.",
        date = "2026-11-30",
        version = "1.0_0"
)
@VersionComments(entries = {
    @VersionComments.Entry(version = "1.0_0", comment = "Initial version")
})
public class J2KWarmup extends JAMSComponent {

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Total length of the warm-up in years. 0 switches the warm-up off. "
            + "Rounded up to a multiple of blockYears.",
            defaultValue = "5"
    )
    public Attribute.Integer warmupYears;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Number of years at the start of the simulation period that are "
            + "repeated (1 = the first year only)",
            defaultValue = "1"
    )
    public Attribute.Integer blockYears;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Instance name of the temporal context to warm up",
            defaultValue = "TimeLoop"
    )
    public Attribute.String temporalContext;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Optional: instance names of further components that must not run "
            + "during the warm-up, separated by semicolons (e.g. a custom component that "
            + "writes a file)",
            defaultValue = ""
    )
    public Attribute.String skipComponents;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Optional: instance names of further components that read their "
            + "input step by step and must be rewound, separated by semicolons. Components "
            + "with \"Reader\" in their class name are rewound automatically.",
            defaultValue = ""
    )
    public Attribute.String rewindComponents;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Optional: further attributes (Double) to set back after the "
            + "warm-up, as context.attribute separated by semicolons, e.g. "
            + "HRULoop.myTotal;J2K.myCounter",
            defaultValue = ""
    )
    public Attribute.String resetAttributes;

    /**
     * Components that only summarise the run, by simple class name.
     */
    private static final Set<String> SUMMARY_CLASSES = new HashSet<String>(Arrays.asList(
            "DataSerializer", "EntityObserver", "DoubleOutput", "SpatialOutputDataStore",
            "LongTermAggregation", "LongTermAggregation_1", "TemporalAggregator",
            "TemporalSumAggregator", "TwoStageTemporalAggregator", "SpatioTemporalAggregator",
            "TwoStageSpatioTemporalAggregator", "TimePeriodAggregator", "QuantileComputer",
            "MonthlyLowFlowDuration", "EventCounter",
            "turnoverYears", "turnoverYearsByClass", "TimeVariableFYW", "check_isotopes"));

    @Override
    public void run() {

        int block = blockYears.getValue();
        int years = warmupYears.getValue();
        if (years <= 0) {
            return;
        }
        if (block < 1) {
            halt("blockYears must be at least 1.");
            return;
        }

        Component c = ((Context) getModel()).getComponent(temporalContext.getValue());
        if (!(c instanceof TemporalContext)) {
            halt("there is no temporal context called \"" + temporalContext.getValue() + "\".");
            return;
        }
        TemporalContext loop = (TemporalContext) c;

        Attribute.TimeInterval ti = loop.timeInterval;
        Attribute.Calendar blockEnd = ti.getStart().clone();
        blockEnd.add(Attribute.Calendar.YEAR, block);
        long steps = 0;
        Attribute.Calendar date = ti.getStart().clone();
        Attribute.Calendar lastStep = date.clone();
        while (date.before(blockEnd)) {
            lastStep = date.clone();
            date.add(ti.getTimeUnit(), ti.getTimeUnitCount());
            steps++;
        }
        if (lastStep.after(ti.getEnd())) {
            halt("the simulation period (" + ti.getStart() + " to " + ti.getEnd()
                    + ") is shorter than the " + block + "-year warm-up block.");
            return;
        }
        int cycles = (years + block - 1) / block;

        // inside an optimiser the bar and the log belong to the optimiser
        boolean showProgress = getContext() == getModel();

        Warmup w = new Warmup(loop);
        WarmupBar bar = null;
        boolean complete = false;
        long startTime = System.currentTimeMillis();
        try {
            w.prepare();
            if (showProgress) {
                getModel().getRuntime().sendInfoMsg("Warm-up: " + cycles * block + " year(s), repeating "
                        + ti.getStart() + " to " + lastStep + " " + cycles
                        + " time(s). Nothing is written or plotted.");
                bar = WarmupBar.install(w.allContexts, getModel().getRuntime(), cycles * block);
            }
            complete = w.execute(cycles, steps, bar);
        } catch (ReflectiveOperationException ex) {
            halt("this JAMS version is not supported (" + ex + ").");
        } finally {
            w.restore(complete);
            if (bar != null) {
                bar.remove();
            }
        }

        if (complete) {
            if (showProgress) {
                getModel().getRuntime().sendInfoMsg(String.format(java.util.Locale.ENGLISH,
                        "Warm-up finished after %.0f s, starting the model run.",
                        (System.currentTimeMillis() - startTime) / 1000.0));
            }
        } else if (getModel().getRuntime().getState() == JAMSRuntime.STATE_PAUSE) {
            getModel().getRuntime().sendErrorMsg(getInstanceName() + ": the model was paused during the "
                    + "warm-up. A warm-up cannot be resumed. Please stop and restart the model.");
        }
    }

    private void halt(String message) {
        getModel().getRuntime().sendHalt(getInstanceName() + ": " + message);
    }

    private static Set<String> split(Attribute.String list) {
        Set<String> result = new LinkedHashSet<String>();
        if (list != null && list.getValue() != null) {
            for (String s : list.getValue().split(";")) {
                if (!s.trim().isEmpty()) {
                    result.add(s.trim());
                }
            }
        }
        return result;
    }

    /**
     * @return true if the component only writes, plots, scores or averages
     */
    private static boolean isSummary(Component c) {
        Class<?> clazz = c.getClass();
        String name = clazz.getSimpleName();
        String full = clazz.getName();
        return c instanceof JAMSGUIComponent
                || SUMMARY_CLASSES.contains(name)
                || name.contains("Writer")
                || name.contains("Collector") || name.contains("Colllector")
                || name.contains("Efficienc")
                || full.startsWith("jams.components.gui.")
                || full.startsWith("jams.components.debug.")
                || full.startsWith("optas.")
                || full.contains(".efficiencies.");
    }

    private static boolean isReader(Component c) {
        return c.getClass().getSimpleName().contains("Reader");
    }

    private static boolean isAggregator(Component c) {
        return c.getClass().getSimpleName().contains("Aggregator");
    }

    private static Field field(Class<?> clazz, String name) throws ReflectiveOperationException {
        Field f = clazz.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /**
     * All work on the model structure. Only lives during run(), so the
     * component itself has no state and can be cloned by parallel optimisers.
     */
    private class Warmup {

        final TemporalContext loop;
        final List<JAMSContext> allContexts = new ArrayList<JAMSContext>();
        final List<JAMSContext> loopContexts = new ArrayList<JAMSContext>();
        final Set<Component> active = Collections.newSetFromMap(new IdentityHashMap<Component, Boolean>());
        final List<Component> readers = new ArrayList<Component>();
        final List<ReaderMark> marks = new ArrayList<ReaderMark>();
        final List<Total> totals = new ArrayList<Total>();
        final List<ContextState> states = new ArrayList<ContextState>();
        Field tracersField, enumeratorField, runCountField, doRunField;

        Warmup(TemporalContext loop) {
            this.loop = loop;
        }

        void prepare() throws ReflectiveOperationException {

            tracersField = field(JAMSContext.class, "dataTracers");
            enumeratorField = field(JAMSContext.class, "runEnumerator");
            runCountField = field(JAMSContext.class, "runCount");
            doRunField = field(JAMSContext.class, "doRun");

            collect((Component) getModel(), allContexts);
            collect(loop, loopContexts);

            Set<String> skipNames = split(skipComponents);
            Set<String> rewindNames = split(rewindComponents);
            Set<String> unknown = new LinkedHashSet<String>(skipNames);
            unknown.addAll(rewindNames);
            List<String> skipped = new ArrayList<String>();

            // 1. decide what runs, what is skipped and what is rewound
            List<ArrayList<Component>> reduced = new ArrayList<ArrayList<Component>>();
            for (JAMSContext context : loopContexts) {
                ArrayList<Component> children = new ArrayList<Component>();
                for (Component child : context.getComponents()) {
                    String name = child.getInstanceName();
                    unknown.remove(name);
                    if (isReader(child) || rewindNames.contains(name)) {
                        readers.add(child);
                    }
                    boolean skip = skipNames.contains(name)
                            || (!(child instanceof Context) && isSummary(child));
                    if (skip) {
                        // keep the position: conditional contexts select children by index
                        JAMSComponent placeholder = new JAMSComponent();
                        placeholder.setInstanceName(name);
                        placeholder.setModel(getModel());
                        children.add(placeholder);
                        skipped.add(name);
                    } else {
                        children.add(child);
                        active.add(child);
                    }
                }
                reduced.add(children);
            }
            if (!unknown.isEmpty()) {
                getModel().getRuntime().sendErrorMsg(J2KWarmup.this.getInstanceName()
                        + ": not found in " + loop.getInstanceName() + ": " + unknown);
            }

            for (Component reader : readers) {
                marks.add(ReaderMark.create(reader));
            }

            // 2. remember the run totals
            findTotals();

            // 3. detach outputs and skipped components
            for (int i = 0; i < loopContexts.size(); i++) {
                JAMSContext context = loopContexts.get(i);
                ContextState s = new ContextState();
                s.context = context;
                s.components = context.getComponents();
                s.tracers = tracersField.get(context);
                s.runCount = runCountField.getLong(context);
                states.add(s);
                context.setComponents(reduced.get(i));
                tracersField.set(context, new DataTracer[0]);
                // the enumerator holds its own copy of the component list
                enumeratorField.set(context, null);
            }

            if (getModel().getRuntime().getDebugLevel() >= JAMS.VERBOSE) {
                List<String> names = new ArrayList<String>();
                for (Total t : totals) {
                    names.add(t.context.getInstanceName() + "." + t.name);
                }
                getModel().getRuntime().println("Warm-up: not run: " + skipped, JAMS.VERBOSE);
                getModel().getRuntime().println("Warm-up: reset afterwards: " + names, JAMS.VERBOSE);
            }
        }

        private void collect(Component c, List<JAMSContext> result) {
            if (c instanceof JAMSContext) {
                result.add((JAMSContext) c);
                for (Component child : ((JAMSContext) c).getComponents()) {
                    collect(child, result);
                }
            }
        }

        /**
         * Run totals: written by an aggregator, and by nothing else in the
         * loop. The attribute may belong to any context in the model, and two
         * contexts can share entities (e.g. a separate reset loop), so writers
         * are compared by attribute name and shared entities.
         */
        private void findTotals() {

            Set<String> extra = split(resetAttributes);
            List<Total> candidates = new ArrayList<Total>();
            List<Total> others = new ArrayList<Total>();

            for (JAMSContext context : allContexts) {
                for (AttributeAccess access : context.getAttributeAccessList()) {
                    if (access.getAccessType() == DataAccessor.READ_ACCESS
                            || !active.contains(access.getComponent())) {
                        continue;
                    }
                    for (String name : access.getAttributeName().split(";")) {
                        (isAggregator(access.getComponent()) ? candidates : others)
                                .add(new Total(context, name));
                    }
                }
            }

            Set<String> done = new HashSet<String>();
            for (Total t : candidates) {
                boolean total = true;
                for (Total o : others) {
                    if (o.name.equals(t.name) && o.sharesEntities(t)) {
                        total = false;
                        break;
                    }
                }
                if (total && done.add(t.context.getInstanceName() + "." + t.name) && t.save()) {
                    totals.add(t);
                }
            }

            for (String entry : extra) {
                int dot = entry.indexOf('.');
                boolean found = false;
                for (JAMSContext context : allContexts) {
                    if (dot > 0 && context.getInstanceName().equals(entry.substring(0, dot))) {
                        Total t = new Total(context, entry.substring(dot + 1));
                        found = done.contains(entry) || t.save();
                        if (found && done.add(entry)) {
                            totals.add(t);
                        }
                    }
                }
                if (!found) {
                    getModel().getRuntime().sendErrorMsg(J2KWarmup.this.getInstanceName()
                            + ": resetAttributes: there is no Double attribute " + entry);
                }
            }
        }

        private boolean running() throws ReflectiveOperationException {
            return doRunField.getBoolean(loop);
        }

        /**
         * @return true if all cycles were completed, false if the model was
         * stopped or paused
         */
        boolean execute(int cycles, long steps, WarmupBar bar) throws ReflectiveOperationException {

            Attribute.TimeInterval ti = loop.timeInterval;
            Component[] children = loop.getComponents().toArray(new Component[0]);

            for (int cycle = 0; cycle < cycles; cycle++) {
                if (cycle > 0) {
                    rewind();
                }
                loop.current.setValue(ti.getStart().getValue());
                for (long step = 0; step < steps; step++) {
                    if (bar != null) {
                        bar.setProgress((cycle + (double) step / steps) / cycles);
                    }
                    for (Component child : children) {
                        if (!running()) {
                            return false;
                        }
                        try {
                            child.run();
                        } catch (Exception ex) {
                            getModel().getRuntime().handle(ex, child.getInstanceName());
                        }
                    }
                    loop.current.add(ti.getTimeUnit(), ti.getTimeUnitCount());
                }
            }
            return running();
        }

        /**
         * Set all readers back to the start of the simulation period. Jumps
         * back to the marked file position where possible. Restarting a reader
         * is always correct but slow, because JAMS reads through all years
         * before the simulation period again.
         */
        private void rewind() {
            for (int i = 0; i < readers.size(); i++) {
                Component reader = readers.get(i);
                try {
                    if (marks.get(i) != null) {
                        marks.get(i).reset();
                    } else {
                        reader.cleanup();
                        reader.init();
                        reader.initAll();
                    }
                } catch (Exception ex) {
                    getModel().getRuntime().handle(ex, reader.getInstanceName());
                }
            }
        }

        void restore(boolean complete) {
            for (ContextState s : states) {
                try {
                    s.context.setComponents(s.components);
                    tracersField.set(s.context, s.tracers);
                    runCountField.setLong(s.context, s.runCount);
                    enumeratorField.set(s.context, null);
                } catch (ReflectiveOperationException ex) {
                    getModel().getRuntime().handle(ex, J2KWarmup.this.getInstanceName());
                }
            }
            if (complete) {
                for (Total t : totals) {
                    t.restore();
                }
                rewind();
                loop.current.setValue(loop.timeInterval.getStart().getValue());
            }
        }
    }

    /**
     * The position of a TSDataStoreReader in its dump file. Besides the file
     * pointer, all primitive fields and all internal dates of the reader and
     * its data store are kept, because JAMS versions differ in what they count
     * while reading (e.g. the lines read since 4.1).
     */
    private static class ReaderMark {

        private final List<Object> owners = new ArrayList<Object>();
        private final List<Field> fields = new ArrayList<Field>();
        private final List<Object> values = new ArrayList<Object>();
        private RandomAccessFile file;
        private long position;

        /**
         * @return null if the reader must be restarted instead
         */
        static ReaderMark create(Component reader) {
            if (reader.getClass() != TSDataStoreReader.class) {
                return null;
            }
            try {
                Object store = field(TSDataStoreReader.class, "store").get(reader);
                if (store == null || store.getClass() != TSDataStore.class) {
                    return null;
                }
                Object dump = field(TSDataStore.class, "dumpFileReader").get(store);
                if (dump == null) {
                    return null;        // not reading from a dump file
                }
                // the file must be the only state of the dump file reader (no buffer)
                ReaderMark mark = new ReaderMark();
                for (Field f : dump.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object value = f.get(dump);
                    if (mark.file != null || !(value instanceof RandomAccessFile)) {
                        return null;
                    }
                    mark.file = (RandomAccessFile) value;
                }
                if (mark.file == null) {
                    return null;
                }
                mark.position = mark.file.getFilePointer();
                mark.add(reader);
                mark.add(store);
                return mark;
            } catch (ReflectiveOperationException ex) {
                return null;
            } catch (IOException ex) {
                return null;
            }
        }

        private void add(Object owner) throws ReflectiveOperationException {
            for (Class<?> c = owner.getClass(); c != null && c != JAMSComponent.class
                    && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    int mod = f.getModifiers();
                    // model attributes (e.g. the model time) are not reader state
                    if (Modifier.isStatic(mod) || Modifier.isFinal(mod)
                            || f.isAnnotationPresent(JAMSVarDescription.class)) {
                        continue;
                    }
                    boolean date = Attribute.Calendar.class.isAssignableFrom(f.getType());
                    if (date || f.getType().isPrimitive()) {
                        f.setAccessible(true);
                        Object value = f.get(owner);
                        owners.add(owner);
                        fields.add(f);
                        values.add(date && value != null ? ((Attribute.Calendar) value).clone() : value);
                    }
                }
            }
        }

        void reset() throws ReflectiveOperationException, IOException {
            for (int i = 0; i < fields.size(); i++) {
                Object value = values.get(i);
                Object current = fields.get(i).get(owners.get(i));
                if (value instanceof Attribute.Calendar && current != null) {
                    // keep the date object, others may hold a reference to it
                    ((Attribute.Calendar) current).setTimeInMillis(
                            ((Attribute.Calendar) value).getTimeInMillis());
                } else {
                    fields.get(i).set(owners.get(i), value);
                }
            }
            file.seek(position);
        }
    }

    private static class ContextState {

        JAMSContext context;
        ArrayList<Component> components;
        Object tracers;
        long runCount;
    }

    /**
     * One attribute of one context, with its values for all entities.
     */
    private static class Total {

        final JAMSContext context;
        final String name;
        private Attribute.Entity[] entities;
        private double[] values;
        private Attribute.Double handle;
        private double handleValue;

        Total(JAMSContext context, String name) {
            this.context = context;
            this.name = name;
        }

        boolean sharesEntities(Total other) {
            if (context == other.context) {
                return true;
            }
            Set<Attribute.Entity> mine = Collections.newSetFromMap(
                    new IdentityHashMap<Attribute.Entity, Boolean>());
            mine.addAll(Arrays.asList(context.getEntities().getEntityArray()));
            for (Attribute.Entity e : other.context.getEntities().getEntityArray()) {
                if (mine.contains(e)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * @return false if this is not an existing Double attribute
         */
        boolean save() {
            Object h = context.getAttributeMap() == null ? null : context.getAttributeMap().get(name);
            if (h instanceof Attribute.Double) {
                handle = (Attribute.Double) h;
                handleValue = handle.getValue();
            } else if (h != null) {
                return false;
            }
            entities = context.getEntities().getEntityArray();
            values = new double[entities.length];
            boolean found = handle != null;
            for (int i = 0; i < entities.length; i++) {
                values[i] = Double.NaN;
                if (entities[i].existsAttribute(name)) {
                    try {
                        values[i] = entities[i].getDouble(name);
                        found = true;
                    } catch (RuntimeException ex) {
                        return false;
                    }
                }
            }
            return found;
        }

        void restore() {
            for (int i = 0; i < entities.length; i++) {
                if (entities[i].existsAttribute(name)) {
                    entities[i].setDouble(name, values[i]);
                }
            }
            if (handle != null) {
                handle.setValue(handleValue);
            }
        }
    }

    /**
     * Shows the warm-up in the JAMSExecInfo progress bar. JAMSExecInfo rewrites
     * the bar text every few milliseconds by calling its updatePBar, so that
     * one is replaced while the warm-up is running.
     */
    private static class WarmupBar implements Runnable {

        private final JAMSRuntime runtime;
        private final JAMSExecInfo info;
        private final JProgressBar bar;
        private final Field updateField, startField;
        private final Runnable original;
        private final int years;
        private volatile double progress = 0;

        private WarmupBar(JAMSExecInfo info, JAMSRuntime runtime, int years)
                throws ReflectiveOperationException {
            this.info = info;
            this.runtime = runtime;
            this.years = years;
            updateField = field(JAMSExecInfo.class, "updatePBar");
            startField = field(JAMSExecInfo.class, "startTime");
            bar = (JProgressBar) field(JAMSExecInfo.class, "jamsProgressBar").get(info);
            original = (Runnable) updateField.get(info);
        }

        /**
         * @return null if there is no visible progress bar. A missing bar must
         * never stop the model.
         */
        static WarmupBar install(List<JAMSContext> contexts, JAMSRuntime runtime, int years) {
            for (JAMSContext context : contexts) {
                for (Component c : context.getComponents()) {
                    if (c instanceof JAMSExecInfo) {
                        try {
                            WarmupBar b = new WarmupBar((JAMSExecInfo) c, runtime, years);
                            if (b.bar != null && b.original != null) {
                                b.updateField.set(c, b);
                                return b;
                            }
                        } catch (ReflectiveOperationException ex) {
                            runtime.println("Warm-up: progress bar not available (" + ex + ")", JAMS.VERBOSE);
                        }
                    }
                }
            }
            return null;
        }

        void setProgress(double progress) {
            this.progress = progress;
        }

        @Override
        public void run() {
            if (runtime.getState() != JAMSRuntime.STATE_RUN) {
                original.run();
                return;
            }
            double p = progress;
            int year = Math.min(years, (int) (p * years) + 1);
            bar.setValue((int) (p * bar.getMaximum()));
            bar.setString(String.format("WARM-UP: year %d of %d (%.0f%%)", year, years, p * 100));
        }

        void remove() {
            try {
                // the time estimate of the model run must not include the warm-up
                startField.setLong(info, System.currentTimeMillis());
                updateField.set(info, original);
            } catch (ReflectiveOperationException ex) {
                runtime.println("Warm-up: could not reset the progress bar (" + ex + ")", JAMS.VERBOSE);
            }
        }
    }
}
