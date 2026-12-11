package app.sahayak

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer

/**
 * Verifies all four bundled 3D GLB assets load cleanly with Google Filament gltfio
 * on the physical Android device (meshopt + WebP + 47 shared animations).
 */
@RunWith(AndroidJUnit4::class)
class BilluFilamentLoadTest {
    @Test
    fun allFourCharactersLoadInFilamentWith47Animations() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync {
            Filament.init()
            Gltfio.init()
            val eng = Engine.create()
            val mp = UbershaderProvider(eng)
            val al = AssetLoader(eng, mp, EntityManager.get())
            val rl = ResourceLoader(eng)
            try {
                for (id in listOf("ginger", "silver", "tuxedo", "brown_tabby")) {
                    val bytes = ctx.assets.open("billu/billu_${id}.glb").use { it.readBytes() }
                    val buf = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
                    val asset = al.createAsset(buf)
                    assertNotNull("GLB failed to parse: $id", asset)
                    rl.loadResources(asset!!)
                    val count = asset.instance.animator.animationCount
                    Log.i("SahayakQA", "Filament loaded $id (${bytes.size / 1024} KB, anims=$count)")
                    assertEquals("Expected 47 animations for $id", 47, count)
                    al.destroyAsset(asset)
                }
            } finally {
                rl.destroy()
                al.destroy()
                mp.destroyMaterials()
                mp.destroy()
                eng.destroy()
            }
        }
    }
}
