package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {
    @Test fun distanceCyberjayaToPutrajaya() {
        val d = Places.distanceM(2.9213, 101.6559, 2.9264, 101.6964)
        assertTrue("was $d", d in 4000.0..5000.0)
    }

    @Test fun distanceText() {
        assertEquals("850 m", Places.distanceText(848.0))
        assertEquals("3.4 km", Places.distanceText(3400.0))
    }

    @Test fun queryContainsFilters() {
        val v = Places.overpassQuery(2.9, 101.6, 5000, vets = true, includeSupermarkets = true)
        assertTrue(v.contains("\"amenity\"=\"veterinary\"") && v.contains("around:5000,2.9,101.6") && !v.contains("supermarket"))
        val s = Places.overpassQuery(2.9, 101.6, 2000, vets = false, includeSupermarkets = true)
        assertTrue(s.contains("\"shop\"=\"pet\"") && s.contains("supermarket"))
    }

    @Test fun fromTagsBuildsPlace() {
        val p = Places.fromTags("node/1", 2.93, 101.66, mapOf("amenity" to "veterinary", "name" to "Klinik Haiwan", "opening_hours" to "24/7", "phone" to "+60 3-1234 5678;+60 12"), 2.9213, 101.6559)!!
        assertEquals(PlaceKind.VET, p.kind)
        assertEquals("Open 24 hours", p.openingHours)
        assertTrue(p.emergency)
        assertEquals("+60 3-1234 5678", p.phone)
        assertNull(Places.fromTags("node/2", 1.0, 1.0, mapOf("shop" to "bakery"), 1.0, 1.0))
    }

    @Test fun tidyRemovesDuplicatesAndSorts() {
        val a = Place("1", "Pet World", PlaceKind.PET_SHOP, 2.93, 101.66, distanceM = 900.0)
        val b = a.copy(id = "2", lat = 2.93001, distanceM = 905.0)
        val c = Place("3", "Vet A", PlaceKind.VET, 2.92, 101.65, distanceM = 100.0)
        assertEquals(listOf("3", "1"), Places.tidy(listOf(a, b, c)).map { it.id })
    }

    @Test fun googleSearchUrlEncoded() {
        val u = Places.googleSearchUrl(true, "Cyberjaya", 0.0, 0.0)
        assertTrue(u, u.endsWith("veterinary+clinic+near+Cyberjaya"))
    }
}
