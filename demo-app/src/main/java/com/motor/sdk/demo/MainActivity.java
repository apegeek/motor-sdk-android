package com.motor.sdk.demo;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import androidx.appcompat.app.AppCompatActivity;
import com.motor.sdk.sender.ui.SenderUI;

public class MainActivity extends AppCompatActivity {
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Button btnStartConnect = findViewById(R.id.btn_start_connect);
        if (btnStartConnect != null) {
            btnStartConnect.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Start the connection flow (Scan QR -> Connect -> Cast)
                    SenderUI.INSTANCE.startConnect(MainActivity.this, null);
                }
            });
        }
    }
}