package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ReadingRepository
import com.example.data.room.AppDatabase
import com.example.data.room.DailyReading
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  private lateinit var db: AppDatabase
  private lateinit var repository: ReadingRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = ReadingRepository(db.readingDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Lecturas Diarias", appName)
  }

  @Test
  fun `room database inserts and retrieves offline readings without network`() = runBlocking {
    val dateCode = "100426"
    val sampleJson = """[{"type":"Primera Lectura","address":"Gn 2, 18-24","content":"El Señor Dios modeló de arcilla todas las bestias del campo."}]"""
    val reading = DailyReading(
      date = dateCode,
      title = "Domingo XXVII del Tiempo Ordinario",
      lectionary = "Leccionario: 140",
      contentJson = sampleJson,
      isFavorite = false
    )

    db.readingDao().insertReading(reading)

    // Verify direct retrieval from Room
    val retrieved = db.readingDao().getReadingByDateDirect(dateCode)
    assertNotNull(retrieved)
    assertEquals("Domingo XXVII del Tiempo Ordinario", retrieved?.title)
    assertEquals("Leccionario: 140", retrieved?.lectionary)

    // Verify repository returns cached reading offline without making network requests
    val result = repository.getReadings(dateCode, "domingo, 4 de octubre de 2026").first()
    assertTrue(result.isSuccess)
    val (title, lectionary, sections) = result.getOrThrow()
    assertEquals("Domingo XXVII del Tiempo Ordinario", title)
    assertEquals("Leccionario: 140", lectionary)
    assertEquals(1, sections.size)
    assertEquals("Primera Lectura", sections[0].type)
    assertEquals("Gn 2, 18-24", sections[0].address)
  }

  @Test
  fun `room database preserves favorites and counts cached days`() = runBlocking {
    val reading1 = DailyReading("100426", "Lectura 1", "", "[]", isFavorite = false)
    val reading2 = DailyReading("100526", "Lectura 2", "", "[]", isFavorite = false)

    db.readingDao().insertReading(reading1)
    db.readingDao().insertReading(reading2)

    val count = db.readingDao().getCachedReadingsCount().first()
    assertEquals(2, count)

    // Toggle favorite
    repository.toggleFavorite("100426")
    val favorites = repository.getFavoriteReadings().first()
    assertEquals(1, favorites.size)
    assertEquals("100426", favorites[0].date)
  }
}
