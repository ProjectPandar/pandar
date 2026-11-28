package zip.iptables.pandar.android.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import zip.iptables.pandar.android.MainActivityViewModel
import zip.iptables.pandar.android.core.di.AppContainer
import zip.iptables.pandar.android.ui.agents.AgentsViewModel
import zip.iptables.pandar.android.ui.agents.DiagnosticsViewModel
import zip.iptables.pandar.android.ui.jobs.DispatchJobViewModel
import zip.iptables.pandar.android.ui.jobs.JobsViewModel
import zip.iptables.pandar.android.ui.printerdetail.PrinterDetailViewModel
import zip.iptables.pandar.android.ui.printers.PrintersViewModel
import zip.iptables.pandar.android.ui.settings.AccessSecurityViewModel
import zip.iptables.pandar.android.ui.settings.SettingsViewModel
import zip.iptables.pandar.android.ui.settings.UsersViewModel

/**
 * Single factory that constructs the app's ViewModels from the [AppContainer] held by
 * [zip.iptables.pandar.android.PandarApplication].
 */
object PandarViewModelFactory {

    fun create(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { MainActivityViewModel(container) }
        initializer { PrintersViewModel(container.pandar, container::reconnectLiveUpdates) }
        initializer { JobsViewModel(container.pandar) }
        initializer { DispatchJobViewModel(container.pandar) }
        initializer { AgentsViewModel(container.pandar) }
        initializer { SettingsViewModel(container) }
        initializer { UsersViewModel(container.pandar) }
        initializer { AccessSecurityViewModel(container.pandar) }
    }

    fun createDetail(container: AppContainer, printerId: String): ViewModelProvider.Factory = viewModelFactory {
        initializer { PrinterDetailViewModel(container.pandar, printerId) }
    }

    fun createDiagnostics(
        container: AppContainer,
        agentId: String,
        serialNumber: String,
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer { DiagnosticsViewModel(container.pandar, agentId, serialNumber) }
    }
}
