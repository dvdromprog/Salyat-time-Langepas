package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CustomDayEntity
import com.example.data.local.CustomMonthEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private lateinit var db: AppDatabase

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Михраб", appName)
  }

  @Test
  fun `save and observe active custom monthly schedule in room`() = runTest {
    val dao = db.customScheduleDao()
    val month = CustomMonthEntity(
      name = "Мечеть Центральная",
      year = 2026,
      month = 11,
      sourceFormat = "CSV",
      isActive = true
    )
    val days = listOf(
      CustomDayEntity(
        monthId = 0,
        dayOfMonth = 1,
        fajrMin = 340,
        sunriseMin = 452,
        dhuhrMin = 735,
        asrMin = 862,
        maghribMin = 968,
        ishaMin = 1075
      ),
      CustomDayEntity(
        monthId = 0,
        dayOfMonth = 2,
        fajrMin = 342,
        sunriseMin = 454,
        dhuhrMin = 735,
        asrMin = 861,
        maghribMin = 966,
        ishaMin = 1073
      )
    )

    dao.saveAndActivateSchedule(month, days)

    val active = dao.observeActiveScheduleForMonth(2026, 11).first()
    assertNotNull(active)
    assertEquals("Мечеть Центральная", active?.month?.name)
    assertEquals(2, active?.days?.size)
    assertEquals(340, active?.days?.first { it.dayOfMonth == 1 }?.fajrMin)
  }
}
