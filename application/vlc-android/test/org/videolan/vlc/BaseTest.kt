package org.videolan.vlc

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.test.core.app.ApplicationProvider
import io.mockk.MockKAnnotations
import io.mockk.clearAllMocks
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.videolan.medialibrary.MLServiceLocator
import org.videolan.medialibrary.interfaces.Medialibrary

@RunWith(RobolectricTestRunner::class)
@Config(application = VLCTestApplication::class, manifest = Config.NONE, sdk = [28])
abstract class BaseTest {
    val context: Context = ApplicationProvider.getApplicationContext()
    val application = (RuntimeEnvironment.application as VLCTestApplication)
    val medialibrary: Medialibrary

    //To prevent Method getMainLooper in android.os.Looper not mocked error when setting value for MutableLiveData
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    init {
        MockKAnnotations.init(this)
        medialibrary = MLServiceLocator.getAbstractMedialibrary().apply { init(context) }
    }

    @Before
    open fun beforeTest() {
        // Must run inside the Robolectric sandbox: setting the main dispatcher from a
        // static @BeforeClass initializes Looper outside of it and breaks the sandbox.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    open fun afterTest() {
        clearAllMocks()
        Dispatchers.resetMain()
    }

    companion object {
        @AfterClass
        @JvmStatic
        fun cleanupTestClass() {
            unmockkAll()
        }
    }
}