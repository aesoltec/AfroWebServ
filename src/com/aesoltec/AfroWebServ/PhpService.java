package com.aesoltec.AfroWebServ;

import android.app.*;
import android.content.*;
import android.os.*;
import java.lang.Process;
import java.io.*;
import java.net.*;

public class PhpService extends Service {
    static volatile int port = 0;
    static volatile String error = null;
    private Process process;
    private PowerManager.WakeLock lock;
    private android.net.wifi.WifiManager.MulticastLock multicast;
    private final Handler main = new Handler(Looper.getMainLooper());
    private long firstCrash;
    private int crashes;

    /** Relance PHP si le système le tue (3 essais par minute au maximum). */
    private void restart(Process dead, String message) {
        if (process != dead) return;
        process = null;
        port = 0;
        if (lock != null && lock.isHeld()) lock.release();
        long now = SystemClock.elapsedRealtime();
        if (now - firstCrash > 60000) { firstCrash = now; crashes = 0; }
        if (++crashes > 3) { error = message; stopSelf(); return; }
        error = "Serveur interrompu, redémarrage…";
        main.postDelayed(new Runnable() { public void run() { if (process == null) startPhp(); } }, 1000);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "stop".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("srv", "Serveur", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PhpService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "srv").setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setContentTitle("AfroWebServ").setContentText("Serveur Mikhmon actif")
                .setContentIntent(open).addAction(new Notification.Action.Builder(null, "Arrêter", stop).build()).build());
        if (process == null) startPhp();
        return START_STICKY;
    }

    private boolean starting;
    private volatile boolean destroyed;

    /** Décompression et préparation hors du fil principal, pour éviter un blocage au démarrage. */
    private void startPhp() {
        if (starting) return;
        starting = true;
        error = null;
        new Thread(new Runnable() { public void run() {
            try {
                File root = new File(getFilesDir(), "htdocs");
                Installer.install(PhpService.this, root);
                Installer.addons(PhpService.this, root);
                main.post(new Runnable() { public void run() { starting = false; if (!destroyed && process == null) launch(); }});
            } catch (final Exception e) {
                main.post(new Runnable() { public void run() { starting = false; error = "Démarrage impossible : " + e.getMessage(); stopSelf(); }});
            }
        }}).start();
    }

    private void launch() {
        try {
            error = null;
            File root = new File(getFilesDir(), "htdocs");
            File tmp = new File(getCacheDir(), "tmp");
            File sessions = new File(getFilesDir(), "sessions");
            tmp.mkdirs(); sessions.mkdirs();
            final int p = freePort(8080);
            final ProcessBuilder pb = new ProcessBuilder(
                    getApplicationInfo().nativeLibraryDir + "/libphp.so",
                    "-d", "session.save_path=" + sessions.getAbsolutePath(),
                    "-d", "sys_temp_dir=" + tmp.getAbsolutePath(),
                    "-d", "upload_tmp_dir=" + tmp.getAbsolutePath(),
                    "-d", "display_errors=0", "-d", "log_errors=1",
                    "-d", "session.cookie_httponly=1", "-d", "session.cookie_samesite=Strict",
                    "-d", "memory_limit=256M", "-d", "max_execution_time=300",
                    "-S", "127.0.0.1:" + p, "-t", root.getAbsolutePath());
            pb.redirectErrorStream(true);
            final Process current = pb.start();
            process = current;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "afrowebserv:php");
            lock.acquire();
            // Nécessaire pour recevoir les annonces MNDP en Wi-Fi.
            if (multicast == null) {
                multicast = ((android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createMulticastLock("afro");
                multicast.acquire();
            }
            // Le serveur n'est annoncé « actif » que lorsqu'il répond réellement.
            new Thread(new Runnable() {
                public void run() {
                    for (int n = 0; n < 150 && process == current; n++) {
                        try (Socket s = new Socket()) {
                            s.connect(new InetSocketAddress("127.0.0.1", p), 500);
                            if (process == current) {
                                port = p;
                            }
                            return;
                        } catch (IOException notYet) { SystemClock.sleep(100); }
                    }
                    if (process == current) { error = "PHP ne répond pas"; stopSelf(); }
                }
            }).start();
            new Thread(new Runnable() {
                public void run() {
                    String last = "";
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(current.getInputStream()))) {
                        String line;
                        while ((line = r.readLine()) != null) last = line;
                    } catch (IOException ignored) { }
                    try {
                        int code = current.waitFor();
                        final String message = "PHP s'est arrêté (code " + code + ") " + last;
                        main.post(new Runnable() { public void run() { restart(current, message); } });
                    } catch (InterruptedException ignored) { }
                }
            }).start();
        } catch (Exception e) {
            error = "Démarrage impossible : " + e.getMessage();
            stopSelf();
        }
    }

    private static int freePort(int from) throws IOException {
        for (int p = from; p < 8100; p++) {
            try (ServerSocket s = new ServerSocket()) {
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress("127.0.0.1", p));
                return p;
            } catch (IOException busy) { }
        }
        throw new IOException("aucun port libre");
    }

    @Override public void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        if (multicast != null && multicast.isHeld()) multicast.release();
        Process p = process;
        process = null;
        port = 0;
        if (p != null) p.destroy();
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
