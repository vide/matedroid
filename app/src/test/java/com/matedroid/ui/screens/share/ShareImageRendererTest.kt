package com.matedroid.ui.screens.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.matedroid.data.map.CountryBorders
import com.matedroid.data.map.SlippyMap
import com.matedroid.data.map.StaticMapRenderer
import com.matedroid.domain.share.ShareFormat
import com.matedroid.domain.share.SharePlace
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** Paints for real. The pictures are left in `build/share-images/` to be looked at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareImageRendererTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val tiles = mockk<StaticMapRenderer>()
    private val borders = CountryBorders(context)
    private val renderer = ShareImageRenderer(borders, tiles)

    private val valencia = GeoPoint(39.47, -0.376)
    private val madrid = GeoPoint(40.417, -3.703)
    private val seville = GeoPoint(37.389, -5.984)
    private val barcelona = GeoPoint(41.387, 2.17)
    private val milan = GeoPoint(45.464, 9.19)
    private val lyon = GeoPoint(45.76, 4.84)

    private fun model(
        format: ShareFormat,
        routes: List<List<GeoPoint>>,
        places: List<SharePlace>,
        figures: Int = 5,
        showPlaces: Boolean = true
    ) = ShareImageModel(
        format = format,
        overline = "Tesla Model 3",
        title = "Mis rutas",
        subtitle = "29 ene – 31 dic 2026",
        figures = listOf(
            "24.959 km" to "Distancia", "612" to "Trayectos", "2sem 3d" to "Tiempo al volante",
            "158 Wh/km" to "Consumo", "80" to "Cargas rápidas", "4" to "Países",
            "3,9 MWh" to "Energía usada", "132 km/h" to "Velocidad máxima", "1.809,53 €" to "Coste de carga",
            "7,25 €" to "Coste por 100 km", "-12,5 °C" to "Habitáculo más caliente", "0,790 €/kWh" to "kWh más caro"
        ).take(figures).map { (value, label) -> ShareImageModel.Figure(value, label) },
        routes = routes,
        places = places,
        showPlaces = showPlaces,
        appName = "MateDroid",
        locale = Locale.forLanguageTag("es")
    )

    private val longRoutes = listOf(
        listOf(valencia, madrid), listOf(madrid, seville), listOf(valencia, barcelona),
        listOf(barcelona, lyon), listOf(lyon, milan)
    )
    private val cities = listOf(
        SharePlace("Valencia", valencia), SharePlace("Madrid", madrid), SharePlace("Sevilla", seville),
        SharePlace("Barcelona", barcelona), SharePlace("Milán", milan)
    )

    private fun save(name: String, bitmap: Bitmap) {
        val dir = File("build/share-images").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `an overview is drawn offline in every format`() = runBlocking {
        for (format in ShareFormat.entries) {
            for (figures in listOf(0, 5, 10, 12)) {
                val bitmap = renderer.render(model(format, longRoutes, cities, figures))
                assertEquals(format.widthPx, bitmap.width)
                assertEquals(format.heightPx, bitmap.height)
                save("overview-${format.name.lowercase()}-$figures", bitmap)
            }
        }
        coVerify(exactly = 0) { tiles.fetchTiles(any()) }
    }

    @Test
    fun `the stats show the car in every format`() = runBlocking {
        fun carImage(name: String) =
            context.assets.open("car_images/$name").use { BitmapFactory.decodeStream(it) }
        val dark = carImage("m3_PMNG_W38B.png")
        val red = carImage("my_PPMR_WY19B.png")
        val records = listOf(
            "812,4 km" to "Trayecto más largo", "118 Wh/km" to "Trayecto más eficiente",
            "23 días" to "Racha más larga", "71,3 kWh" to "Mayor carga", "247 kW" to "Potencia máxima",
            "2.041 m" to "Punto más alto", "39,5 °C" to "Trayecto más caluroso", "-6,0 °C" to "Trayecto más frío",
            "1.104 km" to "Día con más km", "1.809,53 €" to "Coste de carga",
            "31,0 °C" to "Habitáculo más caliente", "0,790 €/kWh" to "kWh más caro"
        ).map { (value, label) -> ShareImageModel.Figure(value, label) }
        for (format in ShareFormat.entries) {
            for ((figures, image) in listOf(0 to dark, 5 to dark, 9 to red, 12 to red, 9 to null)) {
                val stats = model(format, emptyList(), emptyList()).copy(
                    title = "Mis estadísticas de 2026",
                    figures = records.take(figures),
                    car = ShareImageModel.Car(image, "24.959 km")
                )
                val name = "stats-${format.name.lowercase()}-$figures${if (image == null) "-no-car" else ""}"
                save(name, renderer.render(stats))
            }
        }
        coVerify(exactly = 0) { tiles.fetchTiles(any()) }
    }

    @Test
    fun `a short drive is drawn over street tiles`() = runBlocking {
        coEvery { tiles.fetchTiles(any()) } answers {
            firstArg<List<SlippyMap.TilePlacement>>().map {
                it to Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            }
        }
        val drive = listOf(valencia, GeoPoint(39.55, -0.45), GeoPoint(39.64, -0.6))
        val bitmap = renderer.render(model(ShareFormat.PORTRAIT, listOf(drive), emptyList(), 3))

        save("drive-tiles", bitmap)
        // White paper must come out dark, or the white title would vanish.
        val pixel = bitmap.getPixel(bitmap.width / 8, bitmap.height / 2)
        assertTrue("was ${Integer.toHexString(pixel)}", Color.red(pixel) < 60)
    }

    @Test
    fun `hiding places keeps street names out, even up close`() = runBlocking {
        val drive = listOf(valencia, GeoPoint(39.55, -0.45))
        renderer.render(model(ShareFormat.SQUARE, listOf(drive), emptyList(), 3, showPlaces = false))
        coVerify(exactly = 0) { tiles.fetchTiles(any()) }
    }

    @Test
    fun `without connection or without a route there is still a picture`() = runBlocking {
        coEvery { tiles.fetchTiles(any()) } returns emptyList()
        renderer.render(model(ShareFormat.SQUARE, listOf(listOf(valencia, GeoPoint(39.55, -0.45))), emptyList()))
        save("no-route", renderer.render(model(ShareFormat.SQUARE, emptyList(), emptyList())))
    }

    @Test
    fun `the bundled borders cover the world`() = runBlocking {
        val countries = borders.get()
        assertTrue(countries.size > 200)
        val spain = countries.single { it.isoCode == "ES" }
        val x = SlippyMap.lonToWorldPx(madrid.longitude, 0)
        val y = SlippyMap.latToWorldPx(madrid.latitude, 0)
        assertTrue(spain.rings.any { x > it.minX && x < it.maxX && y > it.minY && y < it.maxY })
    }
}
