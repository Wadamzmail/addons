package dev.mutwakil.androidide.contractor.plugin.ui.common

import android.os.Bundle
import android.view.LayoutInflater
import androidx.fragment.app.Fragment
import dev.mutwakil.androidide.contractor.plugin.ContractorPlugin
import dev.mutwakil.androidide.plugins.base.PluginFragmentHelper

abstract class ContractorBaseFragment : Fragment() {

    override fun onGetLayoutInflater(savedInstanceState: Bundle?): LayoutInflater {
        val inflater = super.onGetLayoutInflater(savedInstanceState)
        return PluginFragmentHelper.getPluginInflater(ContractorPlugin.PLUGIN_ID, inflater)
    }
}
