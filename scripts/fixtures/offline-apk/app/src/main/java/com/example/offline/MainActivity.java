package com.example.offline;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        TextView v = findViewById(R.id.hello);
        v.setText(getString(R.string.hello) + " / " + getPackageName());
    }
}
