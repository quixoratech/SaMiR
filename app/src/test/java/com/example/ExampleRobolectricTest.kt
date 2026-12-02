package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.NotificationHelper
import com.example.data.local.CachedMessageEntity
import com.example.data.local.DraftEntity
import com.example.data.local.SaMiRDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SaMiR", appName)
  }

  @Test
  fun `room cached message search filters by keyword`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, SaMiRDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      db.cachedMessageDao().insertAll(
        listOf(
          CachedMessageEntity("m1", "c1", "u1", "Alice", "text", "Let's meet for coffee", 100L),
          CachedMessageEntity("m2", "c1", "u2", "Bob", "text", "Sending voice note now", 200L),
          CachedMessageEntity("m3", "c2", "u1", "Alice", "text", "Coffee shop at 5pm", 300L)
        )
      )
      val results = db.cachedMessageDao().searchLocal("coffee")
      assertEquals(2, results.size)
      assertEquals("m3", results[0].msgId)
      assertEquals("m1", results[1].msgId)
    } finally {
      db.close()
    }
  }

  @Test
  fun `room draft dao roundtrip`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, SaMiRDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      db.draftDao().upsertDraft(DraftEntity("conv_1", "Draft hello", 1234L))
      assertEquals("Draft hello", db.draftDao().getDraft("conv_1")?.text)
      db.draftDao().clearDraft("conv_1")
      assertNull(db.draftDao().getDraft("conv_1"))
    } finally {
      db.close()
    }
  }

  @Test
  fun `notification channels register cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    NotificationHelper.ensureChannels(context)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    assertNotNull(nm.getNotificationChannel(NotificationHelper.CHANNEL_MESSAGES))
    assertNotNull(nm.getNotificationChannel(NotificationHelper.CHANNEL_CALLS))
  }
}
