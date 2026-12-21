package com.practice.securewifi.check.ui

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.practice.securewifi.R
import com.practice.securewifi.check.model.AttackSpeed
import com.practice.securewifi.check.service.ConnectionService
import com.practice.securewifi.check.passwords_lists_selection.ui.PasswordsListsSelectionDialog
import com.practice.securewifi.check.viewmodel.ConnectViewModel
import com.practice.securewifi.check.wifi_points_selection.ui.WifiPointsSelectionDialog
import com.practice.securewifi.core.extensions.checkForWifiPermissions
import com.practice.securewifi.core.extensions.collectOnStarted
import com.practice.securewifi.core.extensions.showLocationRequiredDialogIfNeeded
import com.practice.securewifi.core.util.Colors
import com.practice.securewifi.databinding.DialogCustomAttackSpeedBinding
import com.practice.securewifi.databinding.FragmentConnectBinding
import org.koin.androidx.viewmodel.ext.android.viewModel

class ConnectFragment : Fragment() {

    private val viewModel by viewModel<ConnectViewModel>()

    private var _binding: FragmentConnectBinding? = null

    private val binding get() = _binding!!

    private var mConnection: ServiceConnection? = null

    private var serviceBound = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentConnectBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        startOrBindConnectService()
        setupMenu()
        setClickListeners()
        initObservers()
        super.onViewCreated(view, savedInstanceState)
    }

    private fun setupMenu() {
        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.menu_connect, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                return when (menuItem.itemId) {
                    R.id.menu_attack_speed -> {
                        showAttackSpeedDialog()
                        true
                    }
                    else -> false
                }
            }
        }, viewLifecycleOwner, Lifecycle.State.STARTED)
    }

    private fun showAttackSpeedDialog() {
        val speeds = AttackSpeed.presets
        val labels = speeds.map { getString(it.labelRes!!) }.toMutableList()
        labels.add(getString(R.string.attack_speed_custom_option))
        val currentSpeed = viewModel.attackSpeed.value
        val selectedIndex = if (currentSpeed.isCustom) {
            speeds.size
        } else {
            speeds.indexOfFirst { it.key == currentSpeed.key }.coerceAtLeast(0)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.attack_speed_title)
            .setSingleChoiceItems(labels.toTypedArray(), selectedIndex) { dialog, which ->
                if (which < speeds.size) {
                    viewModel.onAttackSpeedSelected(speeds[which])
                } else {
                    showCustomAttackSpeedDialog()
                }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showCustomAttackSpeedDialog() {
        val binding = DialogCustomAttackSpeedBinding.inflate(layoutInflater)
        val currentSpeed = viewModel.attackSpeed.value
        binding.customSpeedEditText.setText(currentSpeed.perMinute.toString())
        binding.customSpeedEditText.setSelection(binding.customSpeedEditText.text?.length ?: 0)

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.attack_speed_custom_title)
            .setView(binding.root)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val perMinute = binding.customSpeedEditText.text
                    ?.toString()
                    ?.trim()
                    ?.toIntOrNull()
                if (perMinute == null ||
                    perMinute !in AttackSpeed.MIN_PER_MINUTE..AttackSpeed.MAX_PER_MINUTE
                ) {
                    binding.customSpeedInputLayout.error = getString(
                        R.string.attack_speed_custom_error,
                        AttackSpeed.MIN_PER_MINUTE,
                        AttackSpeed.MAX_PER_MINUTE
                    )
                } else {
                    viewModel.onAttackSpeedSelected(AttackSpeed.custom(perMinute))
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun startOrBindConnectService() {
        mConnection = object : ServiceConnection {

            override fun onServiceConnected(className: ComponentName?, binder: IBinder?) {
                val localBinder = binder as ConnectionService.LocalBinder
                val service = localBinder.service
                service.addListener(viewModel)
                val latestData = service.getLatestData()
                viewModel.onRetrieveLatestDataFromService(latestData)
                serviceBound = true
            }

            override fun onServiceDisconnected(className: ComponentName?) {
                serviceBound = false
            }
        }

        mConnection?.let { mConnection ->
            // if service is already running
            if (isMyServiceRunning(ConnectionService::class.java)) {
                val intent = Intent(requireActivity(), ConnectionService::class.java)
                viewModel.onRebindToService()
                requireActivity().bindService(intent, mConnection, Context.BIND_AUTO_CREATE)
            } else {
                viewModel.onSetInitialState()
            }
        }
    }

    private fun initObservers() {
        viewModel.selectedWifiesPreviewUiState.collectOnStarted(
            lifecycleScope,
            lifecycle
        ) { selectedWifiesPreviewUiState ->
            binding.selectedWifiesTextview.text = selectedWifiesPreviewUiState.text
            val textColor = Colors.getThemeColorFromAttr(
                selectedWifiesPreviewUiState.textColor,
                requireActivity()
            )
            textColor?.let {
                binding.selectedWifiesTextview.setTextColor(textColor)
            }
        }
        viewModel.selectedPasswordListsPreviewUiState.collectOnStarted(
            lifecycleScope,
            lifecycle
        ) { selectedPasswordListsPreviewUiState ->
            binding.selectedPasswordsListsTextview.text =
                selectedPasswordListsPreviewUiState.listsText
            val textColor = Colors.getThemeColorFromAttr(
                selectedPasswordListsPreviewUiState.listsTextColor,
                requireActivity()
            )
            if (selectedPasswordListsPreviewUiState.totalPasswordsAmtString != null) {
                binding.passwordsAmt.isVisible = true
                binding.passwordsAmt.text =
                    selectedPasswordListsPreviewUiState.totalPasswordsAmtString
            } else {
                binding.passwordsAmt.isVisible = false
            }
            textColor?.let {
                binding.selectedPasswordsListsTextview.setTextColor(textColor)
            }
        }
        viewModel.securityCheckButtonState.collectOnStarted(
            lifecycleScope,
            lifecycle
        ) { securityCheckButtonState ->
            binding.securityCheckButton.setState(securityCheckButtonState)
        }
        viewModel.attackInfoText.collectOnStarted(lifecycleScope, lifecycle) { attackInfoText ->
            binding.attackInfo.text = attackInfoText
        }
    }

    private fun setClickListeners() {
        binding.passwordsListsLayout.setOnClickListener {
            PasswordsListsSelectionDialog().show(
                parentFragmentManager,
                PasswordsListsSelectionDialog.TAG
            )
        }
        binding.listOfWifiesLayout.setOnClickListener {
            if (checkForWifiPermissions()) {
                WifiPointsSelectionDialog().show(
                    parentFragmentManager,
                    WifiPointsSelectionDialog.TAG
                )
            }
        }
        binding.securityCheckButton.setOnClickListener {
            if (checkForWifiPermissions() &&
                checkForPostNotificationsPermission() &&
                showLocationRequiredDialogIfNeeded()
            ) {
                mConnection?.let { mConnection ->
                    viewModel.onStartCheck()
                    val intent = Intent(requireActivity(), ConnectionService::class.java)
                    androidx.core.content.ContextCompat.startForegroundService(
                        requireActivity(),
                        intent
                    )
                    if (!requireActivity().bindService(
                            intent,
                            mConnection,
                            Context.BIND_AUTO_CREATE
                        )
                    ) {
                        viewModel.onBindToService(false)
                    } else {
                        viewModel.onBindToService(true)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (serviceBound) {
            mConnection?.let { serviceConnection ->
                requireActivity().unbindService(serviceConnection)
            }
        }
        serviceBound = false
        _binding = null
        super.onDestroy()
    }

    private fun checkForPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    requireActivity().applicationContext, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_DENIED
            ) {
                // If permission is not yet granted, ask for the permission
                ActivityCompat.requestPermissions(
                    requireActivity(),
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1
                )
                false
            } else {
                true
            }
        } else {
            true
        }
    }

    private fun isMyServiceRunning(serviceClass: Class<*>): Boolean {
        val manager =
            requireActivity().getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager?
        for (service in manager!!.getRunningServices(Int.MAX_VALUE)) {
            if (serviceClass.name == service.service.className) {
                return true
            }
        }
        return false
    }
}