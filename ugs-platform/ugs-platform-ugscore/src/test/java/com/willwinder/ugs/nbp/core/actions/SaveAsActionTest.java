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

import org.junit.Test;
import org.openide.loaders.SaveAsCapable;
import org.openide.util.Lookup;
import org.openide.util.lookup.Lookups;
import org.openide.windows.TopComponent;

import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SaveAsActionTest {

    @Test
    public void findDocument_shouldUseOpenEditorWhenAnotherPanelIsActive() {
        Lookup document = Lookups.singleton(mock(SaveAsCapable.class));

        Optional<Lookup> result = SaveAsAction.findDocument(Lookup.EMPTY, List.of(createEditor(document)));

        assertEquals(Optional.of(document), result);
    }

    @Test
    public void findDocument_shouldPreferTheDocumentInTheContext() {
        Lookup context = Lookups.singleton(mock(SaveAsCapable.class));
        Lookup otherDocument = Lookups.singleton(mock(SaveAsCapable.class));

        Optional<Lookup> result = SaveAsAction.findDocument(context, List.of(createEditor(otherDocument)));

        assertEquals(Optional.of(context), result);
    }

    @Test
    public void findDocument_shouldBeEmptyWhenNoOpenDocumentCanBeSaved() {
        Optional<Lookup> result = SaveAsAction.findDocument(Lookup.EMPTY, List.of(createEditor(Lookup.EMPTY)));

        assertTrue(result.isEmpty());
    }

    private static TopComponent createEditor(Lookup lookup) {
        TopComponent editor = mock(TopComponent.class);
        when(editor.getLookup()).thenReturn(lookup);
        return editor;
    }
}
