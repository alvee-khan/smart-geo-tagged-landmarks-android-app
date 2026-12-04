package com.cse489.smartlandmarks

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.cse489.smartlandmarks.data.LandmarkRepository
import com.cse489.smartlandmarks.databinding.ActivityMainBinding
import com.cse489.smartlandmarks.ui.ActivityFragment
import com.cse489.smartlandmarks.ui.AddManageFragment
import com.cse489.smartlandmarks.ui.LandmarksFragment
import com.cse489.smartlandmarks.ui.MapFragment
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: LandmarkRepository
    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }

    private var pendingLocationAction: ((Double, Double) -> Unit)? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            pendingLocationAction?.let { fetchDeviceLocation(it) }
        } else {
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
        }
        pendingLocationAction = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        repository = LandmarkRepository(this)

        binding.btnGlobalSync.setOnClickListener {
            syncAllData()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_map -> MapFragment()
                R.id.nav_landmarks -> LandmarksFragment()
                R.id.nav_activity -> ActivityFragment()
                R.id.nav_add -> AddManageFragment()
                else -> MapFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_map
        }

        // Drain any pending offline/polling jobs from previous sessions and refresh cache
        repository.enqueueSyncWorker()
        syncAllData()
    }

    fun syncAllData() {
        binding.progressBar.visibility = View.VISIBLE
        binding.tvGlobalStatus.text = "Syncing with server..."
        repository.enqueueSyncWorker()

        lifecycleScope.launch {
            val online = repository.syncLandmarks()
            val count = repository.landmarks.value.size
            binding.progressBar.visibility = View.GONE
            binding.tvGlobalStatus.text = if (online) {
                "Online • $count landmark(s) synced"
            } else {
                "Offline Mode • Showing $count cached landmark(s)"
            }
        }
    }

    fun showMessage(msg: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        val snackbar = Snackbar.make(binding.rootLayout, msg, Snackbar.LENGTH_LONG)
        if (actionLabel != null && action != null) {
            snackbar.setAction(actionLabel) { action() }
        }
        snackbar.show()
    }

    fun requestLocation(onLocationReady: (Double, Double) -> Unit) {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            fetchDeviceLocation(onLocationReady)
        } else {
            pendingLocationAction = onLocationReady
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchDeviceLocation(onLocationReady: (Double, Double) -> Unit) {
        val tokenSource = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
            .addOnSuccessListener { location ->
                if (location != null) {
                    onLocationReady(location.latitude, location.longitude)
                } else {
                    fusedLocationClient.lastLocation.addOnSuccessListener { last ->
                        if (last != null) {
                            onLocationReady(last.latitude, last.longitude)
                        } else {
                            Toast.makeText(
                                this,
                                "Using default Dhaka GPS coordinates",
                                Toast.LENGTH_SHORT
                            ).show()
                            onLocationReady(23.8103, 90.4125)
                        }
                    }
                }
            }
            .addOnFailureListener {
                onLocationReady(23.8103, 90.4125)
            }
    }
}