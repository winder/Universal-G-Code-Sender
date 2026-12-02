/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.willwinder.universalgcodesender.uielements.toolbar;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPopupMenu;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * ToolbarWithOverflow provides a component which is useful for displaying commonly used
 * actions.  It adds an overflow button when the toolbar becomes too small to show all the
 * available actions.
 *
 * @author Th. Oikonomou
 * @since 7.51
 */
public class ToolbarWithOverflow extends JToolBar {

    private JButton overflowButton;
    private final JPopupMenu popup;
    private final JToolBar overflowToolbar;
    private boolean displayOverflowOnHover = true;
    private boolean updateOverflow = false;
    private static final String PROP_PREF_ICON_SIZE = "PreferredIconSize"; //NOI18N
    private static final String PROP_DRAGGER = "_toolbar_dragger_"; //NOI18N
    private static final String PROP_JDEV_DISABLE_OVERFLOW = "nb.toolbar.overflow.disable"; //NOI18N
    private AWTEventListener awtEventListener;
    private ComponentAdapter componentAdapter;
    // keep track of the overflow popup that is showing, possibly from another overflow button, in order to hide it if necessary
    private static JPopupMenu showingPopup = null;

    /**
     * Creates a new tool bar; orientation defaults to
     * <code>HORIZONTAL</code>.
     */
    public ToolbarWithOverflow() {
        this(HORIZONTAL);
    }

    /**
     * Creates a new tool bar with the specified
     * <code>orientation</code>. The
     * <code>orientation</code> must be either
     * <code>HORIZONTAL</code> or
     * <code>VERTICAL</code>.
     *
     * @param orientation the orientation desired
     */
    public ToolbarWithOverflow(int orientation) {
        this(null, orientation);
    }

    /**
     * Creates a new tool bar with the specified
     * <code>name</code>. The name is used as the title of the undocked tool
     * bar. The default orientation is
     * <code>HORIZONTAL</code>.
     *
     * @param name the name of the tool bar
     */
    public ToolbarWithOverflow(String name) {
        this(name, HORIZONTAL);
    }

    /**
     * Creates a new tool bar with a specified
     * <code>name</code> and
     * <code>orientation</code>. All other constructors call this constructor.
     * If
     * <code>orientation</code> is an invalid value, an exception will be
     * thrown.
     *
     * @param name        the name of the tool bar
     * @param orientation the initial orientation -- it must be
     *                    either <code>HORIZONTAL</code> or <code>VERTICAL</code>
     * @throws IllegalArgumentException if orientation is neither
     *                                  <code>HORIZONTAL</code> nor <code>VERTICAL</code>
     */
    public ToolbarWithOverflow(String name, int orientation) {
        super(name, orientation);
        setupOverflowButton();
        popup = new JPopupMenu();
        popup.setBorderPainted(false);
        popup.setBorder(BorderFactory.createEmptyBorder());
        overflowToolbar = new JToolBar("overflowToolbar", orientation == HORIZONTAL ? VERTICAL : HORIZONTAL);
        overflowToolbar.setFloatable(false);
        overflowToolbar.setBorder(BorderFactory.createLineBorder(UIManager.getColor("controlShadow"), 1));
    }

    private AWTEventListener getAWTEventListener() {
        if (awtEventListener == null) {
            awtEventListener = new AWTEventListener() {
                @Override
                public void eventDispatched(AWTEvent event) {
                    MouseEvent e = (MouseEvent) event;
                    if (isVisible() && !isShowing() && popup.isShowing()) {
                        showingPopup = null;
                        popup.setVisible(false);
                        return;
                    }
                    if (!popup.isShowing() || !overflowButton.isShowing()) {
                        return;
                    }
                    if (e.getID() != MouseEvent.MOUSE_MOVED && e.getID() != MouseEvent.MOUSE_EXITED) {
                        return;
                    }
                    // Keep the menu open while the pointer is over the overflow button, the
                    // popup, or any of its children. Using the popup's real on-screen bounds
                    // matters when PopupFactory shifts the menu (e.g. left over panel content
                    // so it stays on screen in a narrow dock) — the old assumed geometry from
                    // the button position alone closed the menu as soon as the cursor entered
                    // that shifted area.
                    Component source = e.getComponent();
                    if (source != null && (source == overflowButton
                            || SwingUtilities.isDescendingFrom(source, overflowButton)
                            || SwingUtilities.isDescendingFrom(source, popup))) {
                        return;
                    }
                    if (!isPointerInOverflowSafeZone(e.getLocationOnScreen())) {
                        showingPopup = null;
                        popup.setVisible(false);
                    }
                }
            };
        }
        return awtEventListener;
    }

    /**
     * Union of the overflow button and the popup's actual screen bounds.
     */
    private boolean isPointerInOverflowSafeZone(Point screenPoint) {
        if (screenPoint == null || !popup.isShowing() || !overflowButton.isShowing()) {
            return false;
        }
        Rectangle buttonBounds = new Rectangle(overflowButton.getLocationOnScreen(), overflowButton.getSize());
        Rectangle popupBounds = new Rectangle(popup.getLocationOnScreen(), popup.getSize());
        return buttonBounds.union(popupBounds).contains(screenPoint);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        if (!Boolean.TRUE.equals(getClientProperty(PROP_JDEV_DISABLE_OVERFLOW))) {
            Toolkit.getDefaultToolkit().addAWTEventListener(getAWTEventListener(), AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
        }
    }

    @Override
    public void removeNotify() {
        super.removeNotify();
        if (componentAdapter != null) {
            removeComponentListener(componentAdapter);
        }
        if (awtEventListener != null) {
            Toolkit.getDefaultToolkit().removeAWTEventListener(awtEventListener);
        }
    }

    /**
     * Returns whether the overflow should be displayed on hover or not. The
     * default value is <code>true</code>.
     *
     * @return <code>true</code> if overflow is displayed on hover; <code>false</code> otherwise
     */
    public boolean isDisplayOverflowOnHover() {
        return displayOverflowOnHover;
    }

    /**
     * Sets whether the overflow should be displayed on hover or not. The
     * default value is <code>true</code>.
     *
     * @param displayOverflowOnHover if <code>true</code>, the overflow will be displayed on hover;
     *                               <code>false</code> otherwise
     */
    public void setDisplayOverflowOnHover(boolean displayOverflowOnHover) {
        this.displayOverflowOnHover = displayOverflowOnHover;
        setupOverflowButton();
    }

    @Override
    public Dimension getPreferredSize() {
        Component[] comps = getAllComponents();
        Insets insets = getInsets();
        int width = null == insets ? 0 : insets.left + insets.right;
        int height = null == insets ? 0 : insets.top + insets.bottom;
        for (int i = 0; i < comps.length; i++) {
            Component comp = comps[i];
            if (!comp.isVisible()) {
                continue;
            }
            width += getOrientation() == HORIZONTAL ? comp.getPreferredSize().width : comp.getPreferredSize().height;
            height = Math.max(height, (getOrientation() == HORIZONTAL
                    ? (comp.getPreferredSize().height + (insets == null ? 0 : insets.top + insets.bottom))
                    : (comp.getPreferredSize().width) + (insets == null ? 0 : insets.left + insets.right)));
        }
        if (overflowToolbar.getComponentCount() > 0) {
            width += getOrientation() == HORIZONTAL ? overflowButton.getPreferredSize().width : overflowButton.getPreferredSize().height;
        }
        return getOrientation() == HORIZONTAL ? new Dimension(width, height) : new Dimension(height, width);
    }

    @Override
    public void setOrientation(int o) {
        super.setOrientation(o);
        setupOverflowButton();
    }

    @Override
    public void removeAll() {
        super.removeAll();
        overflowToolbar.removeAll();
    }

    @Override
    public void doLayout() {
        if (updateOverflow) {
            updateOverflow = false;
            if (!Boolean.TRUE.equals(getClientProperty(PROP_JDEV_DISABLE_OVERFLOW))) {
                int visibleButtons = computeVisibleButtons();
                if (visibleButtons == -1) {
                    handleOverflowRemoval();
                } else {
                    handleOverflowAddition(visibleButtons);
                }
            }
        }
        super.doLayout();
    }

    @Override
    public void invalidate() {
        updateOverflow = true;
        super.invalidate();
    }

    private void setupOverflowButton() {
        overflowButton = new JButton(getOrientation() == HORIZONTAL
                ? ToolbarArrowIcon.INSTANCE_VERTICAL : ToolbarArrowIcon.INSTANCE_HORIZONTAL) {

        };
        overflowButton.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (popup.isShowing()) {
                    showingPopup = null;
                    popup.setVisible(false);
                } else {
                    displayOverflow();
                }
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                if (showingPopup != null && showingPopup != popup) {
                    showingPopup.setVisible(false);
                    showingPopup = null;
                }
                if (displayOverflowOnHover) {
                    displayOverflow();
                }
            }
        });
    }

    private void displayOverflow() {
        if (!overflowButton.isShowing()) {
            return;
        }
        int x = getOrientation() == HORIZONTAL ? overflowButton.getLocationOnScreen().x : overflowButton.getLocationOnScreen().x + overflowButton.getWidth();
        int y = getOrientation() == HORIZONTAL ? overflowButton.getLocationOnScreen().y + overflowButton.getHeight() : overflowButton.getLocationOnScreen().y;
        popup.setLocation(x, y);
        showingPopup = popup;
        popup.setVisible(true);
    }

    private int computeVisibleButtons() {
        if (isShowing()) {
            int w = getOrientation() == HORIZONTAL ? overflowButton.getIcon().getIconWidth() + 4 : getWidth() - getInsets().left - getInsets().right;
            int h = getOrientation() == HORIZONTAL ? getHeight() - getInsets().top - getInsets().bottom : overflowButton.getIcon().getIconHeight() + 4;
            overflowButton.setMaximumSize(new Dimension(w, h));
            overflowButton.setMinimumSize(new Dimension(w, h));
            overflowButton.setPreferredSize(new Dimension(w, h));
        }
        handleIconResize();
        Component[] comps = getAllComponents();
        int sizeSoFar = 0;
        int maxSize = getOrientation() == HORIZONTAL ? getWidth() : getHeight();
        int overflowButtonSize = getOrientation() == HORIZONTAL ? overflowButton.getPreferredSize().width : overflowButton.getPreferredSize().height;
        int showingButtons = 0; // all that return true from isVisible()
        int visibleButtons = 0; // all visible that fit into the given space (maxSize)
        Insets insets = getInsets();
        if (null != insets) {
            sizeSoFar = getOrientation() == HORIZONTAL ? insets.left + insets.right : insets.top + insets.bottom;
        }
        for (int i = 0; i < comps.length; i++) {
            Component comp = comps[i];
            if (!comp.isVisible()) {
                continue;
            }
            if (showingButtons == visibleButtons) {
                int size = getOrientation() == HORIZONTAL ? comp.getPreferredSize().width : comp.getPreferredSize().height;
                if (sizeSoFar + size <= maxSize) {
                    sizeSoFar += size;
                    visibleButtons++;
                }
            }
            showingButtons++;
        }
        if (visibleButtons < showingButtons && visibleButtons > 0 && sizeSoFar + overflowButtonSize > maxSize) {
            // overflow button needed but would not have enough space, remove one more button
            visibleButtons--;
        }
        if (visibleButtons == 0 && comps.length > 0 && isDragger(comps[0])) {
            visibleButtons = 1; // always include the dragger if present
        }
        if (visibleButtons == showingButtons) {
            visibleButtons = -1;
        }
        return visibleButtons;
    }

    private static boolean isDragger(Component c) {
        return c instanceof JComponent && Boolean.TRUE.equals(((JComponent) c).getClientProperty(PROP_DRAGGER));
    }

    private void handleOverflowAddition(int visibleButtons) {
        if (overflowToolbar.getComponentCount() > 0 && visibleButtons == getComponentCount() - 1) {
            return;
        }
        Component[] comps = getAllComponents();
        removeAll();
        overflowToolbar.setOrientation(getOrientation() == HORIZONTAL ? VERTICAL : HORIZONTAL);
        popup.removeAll();

        for (Component comp : comps) {
            if (visibleButtons > 0) {
                add(comp);
                if (comp.isVisible()) {
                    visibleButtons--;
                }
            } else {
                overflowToolbar.add(comp);
            }
        }
        popup.add(overflowToolbar);
        add(overflowButton);
    }

    private void handleOverflowRemoval() {
        if (overflowToolbar.getComponentCount() == 0) {
            return;
        }
        remove(overflowButton);
        handleIconResize();
        for (Component comp : overflowToolbar.getComponents()) {
            add(comp);
        }
        overflowToolbar.removeAll();
        popup.removeAll();
    }

    private void handleIconResize() {
        for (Component comp : overflowToolbar.getComponents()) {
            boolean smallToolbarIcons = getClientProperty(PROP_PREF_ICON_SIZE) == null;
            if (smallToolbarIcons) {
                ((JComponent) comp).putClientProperty(PROP_PREF_ICON_SIZE, null);
            } else {
                ((JComponent) comp).putClientProperty(PROP_PREF_ICON_SIZE, 24);
            }
        }
    }

    private Component[] getAllComponents() {
        if (overflowToolbar.getComponentCount() == 0) {
            return getComponents();
        } else {
            Component[] toolbarComps;
            if (getComponentCount() > 0) {
                toolbarComps = new Component[getComponentCount() - 1];
                System.arraycopy(getComponents(), 0, toolbarComps, 0, toolbarComps.length);
            } else {
                toolbarComps = new Component[0];
            }
            Component[] overflowComps = overflowToolbar.getComponents();
            Component[] comps = new Component[toolbarComps.length + overflowComps.length];
            System.arraycopy(toolbarComps, 0, comps, 0, toolbarComps.length);
            System.arraycopy(overflowComps, 0, comps, toolbarComps.length, overflowComps.length);
            return comps;
        }
    }

}
