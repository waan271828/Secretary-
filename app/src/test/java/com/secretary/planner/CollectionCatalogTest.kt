package com.secretary.planner
import org.junit.Assert.*
import org.junit.Test
class CollectionCatalogTest{
    @Test fun renameKeepsIdentityAndItems(){
        val item=newReferenceItem("映画","movies","Movie")
        val state=State(tasks=listOf(item))
        val before=CollectionCatalog.visibleRecords(state).getValue("movies")
        val renamed=CollectionCatalog.change(state,before.copy(name="Cinema"))
        assertEquals(listOf(item),renamed.tasks)
        assertEquals("Cinema",CollectionCatalog.visibleRecords(renamed).getValue("movies").name)
        assertEquals(setOf("movies"),renamed.collectionPending)
    }
    @Test fun emptyListAndDeletionAreRecoverable(){
        val record=CollectionCatalog.create("Reading")
        val state=CollectionCatalog.change(State(),record)
        val deleted=CollectionCatalog.change(state,record.copy(deleted=true))
        assertTrue(deleted.collections.getValue(record.id).deleted)
        assertFalse(CollectionCatalog.change(deleted,record).collections.getValue(record.id).deleted)
    }
    @Test fun concurrentRenameDoesNotOverwrite(){
        val original=CollectionRecord("x","映画","Movies")
        val local=original.copy(name="Cinema")
        val remote=original.copy(name="Films")
        val state=State(collections=mapOf("x" to local),collectionBase=mapOf("x" to original),collectionPending=setOf("x"))
        val merged=CollectionCatalog.merge(state,mapOf("x" to remote))
        assertEquals(local,merged.first.collections["x"])
        assertEquals(remote,merged.second.single().remote)
        assertEquals(remote,CollectionCatalog.resolve(merged.first,merged.second.single(),false).collections["x"])
    }
    @Test fun deletingLastItemPreservesCollection(){
        val item=newReferenceItem("本","books","Book")
        val before=State(tasks=listOf(item))
        val after=CollectionCatalog.preserveLastItem(before,State())
        assertEquals("本",after.collections.getValue("books").sourceName)
    }
}
