package com.motor.sdk.sender.ui.connection

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.motor.sdk.sender.R

import android.widget.TextView

class ConnectingFragment : Fragment() {
    
    private var deviceName: String? = null
    private var tvConnecting: TextView? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deviceName = arguments?.getString(ARG_DEVICE_NAME)
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_connecting, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        tvConnecting = view.findViewById<TextView>(R.id.tvConnecting)
        if (deviceName != null) {
            tvConnecting?.text = "正在连接到 $deviceName..."
        }
    }
    
    fun updateStatus(status: String) {
        tvConnecting?.text = status
    }
    
    companion object {
        private const val ARG_DEVICE_NAME = "device_name"
        
        fun newInstance(deviceName: String = "") = ConnectingFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_DEVICE_NAME, deviceName)
            }
        }
    }
}