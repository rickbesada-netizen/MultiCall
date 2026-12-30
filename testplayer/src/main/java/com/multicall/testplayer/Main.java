package com.multicall.testplayer;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class Main extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        startForegroundService(new Intent(this, Player.class));
    }
}
