package app.organicmaps.syria.places

import app.organicmaps.syria.places.ListSyncPlan.Action
import app.organicmaps.syria.places.ListSyncPlan.Local
import app.organicmaps.syria.places.ListSyncPlan.Remote
import app.organicmaps.syria.places.ListSyncPlan.Synced
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListSyncPlanTest {
    private val a = Local("hash-a", empty = false)
    private val b = Local("hash-b", empty = false)

    private fun live(version: Int, sha: String) = Remote(version, deleted = false, sha256 = sha)

    private fun deleted(version: Int) = Remote(version, deleted = true, sha256 = null)

    @Test
    fun newListGoesUp() {
        assertEquals(Action.Upload(null), ListSyncPlan.plan(a, null, null))
        // A list deleted on the server comes back when this device makes one with that file name.
        assertEquals(Action.Upload(null), ListSyncPlan.plan(a, null, deleted(4)))
    }

    @Test
    fun newDeviceGetsTheLists() {
        assertEquals(Action.Download(3), ListSyncPlan.plan(null, null, live(3, "hash-a")))
        assertNull(ListSyncPlan.plan(null, null, deleted(3)))
        // The empty default list of a new install is replaced, not kept as a copy.
        assertEquals(Action.Download(3), ListSyncPlan.plan(Local("empty", empty = true), null, live(3, "hash-a")))
        // The same file on both sides: nothing to send.
        assertEquals(Action.Adopt("hash-a", 3), ListSyncPlan.plan(a, null, live(3, "hash-a")))
        // Two different lists with one file name: both are kept.
        assertEquals(Action.KeepBoth(3), ListSyncPlan.plan(b, null, live(3, "hash-a")))
    }

    @Test
    fun unchangedListsStayAsTheyAre() {
        assertNull(ListSyncPlan.plan(a, Synced("hash-a", 2), live(2, "hash-a")))
    }

    @Test
    fun changeHereGoesUp() {
        assertEquals(Action.Upload(2), ListSyncPlan.plan(b, Synced("hash-a", 2), live(2, "hash-a")))
        assertEquals(Action.DeleteRemote(2), ListSyncPlan.plan(null, Synced("hash-a", 2), live(2, "hash-a")))
        assertEquals(Action.Forget, ListSyncPlan.plan(null, Synced("hash-a", 2), deleted(2)))
    }

    @Test
    fun changeOnAnotherDeviceComesDown() {
        assertEquals(Action.Download(3), ListSyncPlan.plan(a, Synced("hash-a", 2), live(3, "hash-c")))
        assertEquals(Action.DeleteLocal, ListSyncPlan.plan(a, Synced("hash-a", 2), deleted(3)))
        assertEquals(Action.Forget, ListSyncPlan.plan(null, Synced(null, 2), deleted(3)))
    }

    @Test
    fun serverThatLostTheListGetsItBackInsteadOfDeletingIt() {
        assertEquals(Action.Upload(null), ListSyncPlan.plan(a, Synced("hash-a", 2), null))
        assertEquals(Action.Forget, ListSyncPlan.plan(null, Synced("hash-a", 2), null))
    }

    @Test
    fun changesOnBothSides() {
        assertEquals(Action.KeepBoth(3), ListSyncPlan.plan(b, Synced("hash-a", 2), live(3, "hash-c")))
        // The same edit on both: no copy.
        assertEquals(Action.Adopt("hash-b", 3), ListSyncPlan.plan(b, Synced("hash-a", 2), live(3, "hash-b")))
        // An edit wins over a deletion, wherever each happened.
        assertEquals(Action.Upload(null), ListSyncPlan.plan(b, Synced("hash-a", 2), deleted(3)))
        assertEquals(Action.Download(3), ListSyncPlan.plan(null, Synced("hash-a", 2), live(3, "hash-c")))
    }

    @Test
    fun downloadedFileIsAdoptedOnTheNextPass() {
        // Right after a download the hash is unknown: the file the core wrote is taken as synced, not sent back.
        assertEquals(
            Action.Adopt("hash-x", 3),
            ListSyncPlan.plan(Local("hash-x", false), Synced(null, 3), live(3, "hash-a")),
        )
        // Unless the list changed on the server meanwhile.
        assertEquals(Action.Download(4), ListSyncPlan.plan(Local("hash-x", false), Synced(null, 3), live(4, "hash-d")))
    }

    private val kml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://earth.google.com/kml/2.2">
        <Document>
          <Style id="placemark-red"/>
          <name>Work &amp; family</name>
          <visibility>1</visibility>
          <ExtendedData xmlns:mwm="https://omaps.app">
            <mwm:name>
              <mwm:lang code="default">Work &amp; family</mwm:lang>
              <mwm:lang code="ar"><![CDATA[العمل والعائلة]]></mwm:lang>
            </mwm:name>
          </ExtendedData>
          <Placemark>
            <name>Office</name>
            <ExtendedData xmlns:mwm="https://omaps.app">
              <mwm:name>
                <mwm:lang code="default">Office</mwm:lang>
              </mwm:name>
            </ExtendedData>
          </Placemark>
        </Document>
        </kml>
    """.trimIndent()

    @Test
    fun readsAndRenamesTheListNotItsBookmarks() {
        assertEquals("Work & family", ListSyncPlan.listName(kml))
        val renamed = ListSyncPlan.renameList(kml, "Work & family (نسخة من Pixel 5)")
        val newName = "<![CDATA[Work & family (نسخة من Pixel 5)]]>"
        assertEquals("Work & family (نسخة من Pixel 5)", ListSyncPlan.listName(renamed))
        assertTrue(renamed.contains("<mwm:lang code=\"default\">$newName</mwm:lang>"))
        assertTrue(renamed.contains("<mwm:lang code=\"ar\">$newName</mwm:lang>"))
        // The bookmark keeps its name.
        assertTrue(renamed.contains("<name>Office</name>"))
        assertTrue(renamed.contains("<mwm:lang code=\"default\">Office</mwm:lang>"))
    }

    @Test
    fun knowsEmptyLists() {
        assertTrue(ListSyncPlan.hasPlacemarks(kml))
        assertFalse(ListSyncPlan.hasPlacemarks(kml.substringBefore("<Placemark>") + "</Document></kml>"))
    }

    @Test
    fun copyFileNamesAreFree() {
        assertEquals("Work (Pixel 5).kml", ListSyncPlan.copyFileName("Work.kml", "Pixel 5", emptySet()))
        assertEquals(
            "Work (Pixel 5) 2.kml",
            ListSyncPlan.copyFileName("Work.kml", "Pixel 5", setOf("Work (Pixel 5).kml")),
        )
        assertEquals("Work (TabA).kml", ListSyncPlan.copyFileName("Work.kml", "Tab/A", emptySet()))
    }
}
