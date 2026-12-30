/*
    Copyright 2026 Joacim Breiler

    This file is part of Universal Gcode Sender (UGS).

    UGS is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    UGS is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with UGS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.willwinder.ugs.nbp.core.actions;

import com.willwinder.ugs.nbp.lib.EditorUtils;
import com.willwinder.ugs.nbp.lib.services.LocalizingService;
import org.apache.commons.lang3.StringUtils;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionRegistration;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.loaders.SaveAsCapable;
import org.openide.util.ContextAwareAction;
import org.openide.util.Exceptions;
import org.openide.util.Lookup;
import org.openide.util.Utilities;
import org.openide.util.WeakListeners;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.event.ActionEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * A replacement for the built-in SaveAsAction that lets the active
 * {@link SaveAsCapable} document contribute selectable file formats through
 * {@link SaveAsFileFilterProvider}. Documents that do not implement that interface behave exactly
 * like the platform default.
 * <p>
 * Unlike the platform default it is available whenever a document that can be saved is open, even
 * if another panel such as the design settings has the focus.
 *
 * @author Joacim Breiler
 */
@ActionID(category = "File", id = "com.willwinder.ugs.nbp.core.actions.SaveAsAction")
@ActionRegistration(displayName = "Save As...", lazy = false)
@ActionReference(path = LocalizingService.MENU_FILE, position = 1600)
public final class SaveAsAction extends AbstractAction implements ContextAwareAction {

    private final Lookup context;
    /**
     * The registry only holds this weakly, so it needs to be referenced for as long as the action lives.
     */
    private final transient PropertyChangeListener registryListener = _ -> refreshEnabled();
    private boolean isListeningToRegistry;

    public SaveAsAction() {
        this(Utilities.actionsGlobalContext());
    }

    private SaveAsAction(Lookup context) {
        super("Save As...");
        this.context = context;
        putValue("noIconInMenu", Boolean.TRUE);
        setEnabled(false);
    }

    @Override
    public boolean isEnabled() {
        refreshEnabled();
        return super.isEnabled();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Lookup document = findDocument().orElse(null);
        if (document == null) {
            return;
        }

        SaveAsCapable saveAs = document.lookup(SaveAsCapable.class);
        File newFile = getNewFileName(saveAs, document.lookup(DataObject.class));
        if (null == newFile) {
            return;
        }

        try {
            File targetFolder = newFile.getParentFile();
            if (null == targetFolder) {
                throw new IOException(newFile.getAbsolutePath());
            }
            FileObject newFolder = FileUtil.createFolder(targetFolder);
            saveAs.saveAs(newFolder, newFile.getName());
        } catch (IOException ioE) {
            Exceptions.printStackTrace(ioE);
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, null, ioE);
        }
    }

    private File getNewFileName(SaveAsCapable saveAs, DataObject dataObject) {
        File newFile = null;
        if (null != dataObject) {
            FileObject currentFileObject = dataObject.getPrimaryFile();
            newFile = FileUtil.toFile(currentFileObject);
            if (null == newFile) {
                newFile = new File(currentFileObject.getNameExt());
            }
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save As");
        chooser.setMultiSelectionEnabled(false);
        applyFileFilters(chooser, saveAs);
        if (null != newFile) {
            chooser.setSelectedFile(newFile);
            FileUtil.preventFileChooserSymlinkTraversal(chooser, newFile.getParentFile());
        }

        File origFile = newFile;
        while (true) {
            if (JFileChooser.APPROVE_OPTION != chooser.showSaveDialog(WindowManager.getDefault().getMainWindow())) {
                return null;
            }

            File selectedFile = applyExtension(chooser.getSelectedFile(), chooser.getFileFilter());
            if (null == selectedFile) {
                return null;
            }

            if (selectedFile.equals(origFile)) {
                NotifyDescriptor nd = new NotifyDescriptor.Message("The selected file is the same as the current file.", NotifyDescriptor.INFORMATION_MESSAGE);
                DialogDisplayer.getDefault().notify(nd);
            } else if (selectedFile.exists()) {
                NotifyDescriptor nd = new NotifyDescriptor.Confirmation("Are you sure you want to overwrite the file " + selectedFile.getName() + "?", "Overwrite existing file", NotifyDescriptor.YES_NO_OPTION, NotifyDescriptor.QUESTION_MESSAGE);
                if (NotifyDescriptor.YES_OPTION == DialogDisplayer.getDefault().notify(nd)) {
                    return selectedFile;
                }
            } else {
                return selectedFile;
            }
        }
    }

    private void applyFileFilters(JFileChooser chooser, SaveAsCapable saveAs) {
        if (!(saveAs instanceof SaveAsFileFilterProvider provider)) {
            return;
        }

        List<FileFilter> fileFilters = provider.getSaveAsFileFilters();
        if (fileFilters == null || fileFilters.isEmpty()) {
            return;
        }

        chooser.setAcceptAllFileFilterUsed(false);
        fileFilters.forEach(chooser::addChoosableFileFilter);
        chooser.setFileFilter(fileFilters.getFirst());
    }

    private File applyExtension(File file, FileFilter fileFilter) {
        if (file == null || !(fileFilter instanceof FileNameExtensionFilter extensionFilter)) {
            return file;
        }

        boolean hasExtension = false;
        for (String extension : extensionFilter.getExtensions()) {
            if (StringUtils.endsWithIgnoreCase(file.getName(), "." + extension)) {
                hasExtension = true;
                break;
            }
        }

        if (hasExtension) {
            return file;
        }
        return new File(file.getParentFile(), file.getName() + "." + extensionFilter.getExtensions()[0]);
    }

    @Override
    public Action createContextAwareInstance(Lookup actionContext) {
        return new SaveAsAction(actionContext);
    }

    @Override
    public synchronized void addPropertyChangeListener(PropertyChangeListener listener) {
        super.addPropertyChangeListener(listener);
        if (!isListeningToRegistry) {
            isListeningToRegistry = true;
            TopComponent.Registry registry = TopComponent.getRegistry();
            registry.addPropertyChangeListener(WeakListeners.propertyChange(registryListener, registry));
        }
    }

    private void refreshEnabled() {
        setEnabled(findDocument().isPresent());
    }

    private Optional<Lookup> findDocument() {
        return findDocument(context, EditorUtils.getOpenEditors());
    }

    /**
     * Finds the document to save, preferring the one in the current context over other open editors.
     *
     * @param context     the context of the action
     * @param openEditors all open editors
     * @return the lookup of the document, or empty if there is no document that can be saved
     */
    static Optional<Lookup> findDocument(Lookup context, List<TopComponent> openEditors) {
        return Stream.concat(Stream.of(context), openEditors.stream().map(TopComponent::getLookup))
                .filter(lookup -> lookup.lookup(SaveAsCapable.class) != null)
                .findFirst();
    }
}
