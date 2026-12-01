package com.example.mirda2;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_ENABLE_BT = 1;
    private static final int REQUEST_DISCOVERABLE = 2;
    private static final int PERMISSION_REQUEST_CODE = 123;
    private static final int HOST_PERMISSION_REQUEST_CODE = 124;
    private static final UUID MY_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothLeScanner bleScanner;
    private volatile BluetoothServerSocket serverSocket;
    private BluetoothSocket connectingSocket;
    private ConnectedThread connectedThread;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable finishDiscovery = this::finishDiscovery;
    private ListView lvDevices;
    private Button btnScan;
    private Button btnHost;
    private Button btnSend;
    private EditText etMessage;
    private TextView tvStatus;
    private TextView tvLocalBluetoothId;
    private TextView tvConversation;
    private ScrollView conversationScroll;
    private ArrayAdapter<String> deviceAdapter;
    private final Map<String, BluetoothDevice> devices = new LinkedHashMap<>();
    private final Set<String> pairedAddresses = new HashSet<>();
    private final Set<String> nearbyAddresses = new HashSet<>();
    private boolean receiverRegistered;
    private boolean initialScanRequested;
    private boolean scanActive;
    private boolean bleScanActive;
    private boolean pendingScan;
    private boolean pendingConnect;
    private boolean connecting;
    private boolean pendingHost;
    private volatile boolean hostMode;
    private final ScanCallback bleScanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            addDevice(result.getDevice());
        }

        @Override
        public void onBatchScanResults(java.util.List<ScanResult> results) {
            for (ScanResult result : results) addDevice(result.getDevice());
        }

        @Override
        public void onScanFailed(int errorCode) {
            bleScanActive = false;
            if (!scanActive) setStatus("Bluetooth scan failed (" + errorCode + ")");
        }
    };

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = getBluetoothDevice(intent);
                if (device != null) addDevice(device);
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                scanActive = false;
                if (!bleScanActive) {
                    setStatus(connectedThread == null ? "Scan complete" : "Connected");
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        lvDevices = findViewById(R.id.lvDevices);
        btnScan = findViewById(R.id.btnScan);
        btnHost = findViewById(R.id.btnHost);
        btnSend = findViewById(R.id.btnSend);
        etMessage = findViewById(R.id.etMessage);
        tvStatus = findViewById(R.id.tvStatus);
        tvLocalBluetoothId = findViewById(R.id.tvLocalBluetoothId);
        tvConversation = findViewById(R.id.tvConversation);
        conversationScroll = findViewById(R.id.conversationScroll);

        deviceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1,
                new ArrayList<>());
        lvDevices.setAdapter(deviceAdapter);
        setConnectionControls(false);

        btnScan.setOnClickListener(v -> beginBluetoothAction(false));
        btnHost.setOnClickListener(v -> beginHostMode());
        btnSend.setOnClickListener(v -> sendMessage());
        lvDevices.setOnItemClickListener((parent, view, position, id) -> {
            String address = new ArrayList<>(devices.keySet()).get(position);
            BluetoothDevice device = devices.get(address);
            if (device != null) beginBluetoothAction(true);
            if (device != null && hasBluetoothPermissions()) connectToDevice(device);
        });

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter == null) {
            setStatus("Bluetooth is not supported on this device");
            btnScan.setEnabled(false);
            return;
        }

    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothDevice.ACTION_FOUND);
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(discoveryReceiver, filter);
            }
            receiverRegistered = true;
        }
        if (!initialScanRequested && bluetoothAdapter != null) {
            initialScanRequested = true;
            beginBluetoothAction(false);
        }
    }

    @Override
    protected void onStop() {
        stopDiscoveryForLifecycle();
        if (receiverRegistered) {
            unregisterReceiver(discoveryReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    private void stopDiscoveryForLifecycle() {
        closeServerSocket();
        if (hostMode) {
            hostMode = false;
            pendingHost = false;
        }
        if (bluetoothAdapter != null && hasBluetoothPermissions()) {
            try {
                if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
                if (bleScanner != null && bleScanActive) bleScanner.stopScan(bleScanCallback);
            } catch (SecurityException ignored) {
            }
        }
        mainHandler.removeCallbacks(finishDiscovery);
        boolean wasScanning = scanActive || bleScanActive;
        scanActive = false;
        bleScanActive = false;
        if (wasScanning && connectedThread == null && !isFinishing()) {
            setStatus("Scan paused");
        }
    }

    private void beginBluetoothAction(boolean connect) {
        pendingConnect = connect;
        pendingScan = !connect;
        if (!hasBluetoothPermissions()) {
            ActivityCompat.requestPermissions(this, requiredRuntimePermissions(),
                    PERMISSION_REQUEST_CODE);
            return;
        }
        continueBluetoothAction();
    }

    private String[] requiredRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT};
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        }
        return new String[0];
    }

    private boolean hasHostPermissions() {
        if (!hasBluetoothPermissions()) return false;
        return Build.VERSION.SDK_INT < 31 ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void beginHostMode() {
        pendingHost = true;
        if (!hasBluetoothPermissions()) {
            ActivityCompat.requestPermissions(this, requiredRuntimePermissions(),
                    PERMISSION_REQUEST_CODE);
            return;
        }
        if (Build.VERSION.SDK_INT >= 31 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE)
                        != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.BLUETOOTH_ADVERTISE},
                    HOST_PERMISSION_REQUEST_CODE);
            return;
        }
        continueHostMode();
    }

    private void continueHostMode() {
        try {
            if (!bluetoothAdapter.isEnabled()) {
                pendingHost = true;
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
                        REQUEST_ENABLE_BT);
                return;
            }
            hostMode = true;
            Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(discoverable, REQUEST_DISCOVERABLE);
        } catch (SecurityException e) {
            hostMode = false;
            setStatus("Bluetooth permission is required");
        }
    }

    private void startHostServer() {
        if (serverSocket != null) return;
        finishDiscovery();
        hostMode = true;
        setStatus("Visible • waiting for a client");
        new Thread(() -> {
            while (hostMode && !isFinishing() && !isDestroyed()) {
                BluetoothServerSocket listener = null;
                try {
                    listener = bluetoothAdapter.listenUsingRfcommWithServiceRecord("MIRDA", MY_UUID);
                    serverSocket = listener;
                    BluetoothSocket socket = listener.accept();
                    closeServerSocket();
                    if (isFinishing() || isDestroyed()) {
                        closeQuietly(socket);
                        return;
                    }
                    ConnectedThread thread =
                            new ConnectedThread(socket, socket.getRemoteDevice());
                    connectedThread = thread;
                    thread.start();
                    runOnUiThread(() -> {
                        hostMode = false;
                        setConnectionControls(true);
                        setStatus("Connected to " + safeDeviceName(socket.getRemoteDevice()));
                        appendConversation("Connected to "
                                + safeDeviceName(socket.getRemoteDevice()));
                    });
                    return;
                } catch (IOException e) {
                    closeServerSocket();
                    if (!hostMode) return;
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                } catch (SecurityException e) {
                    closeServerSocket();
                    if (hostMode) runOnUiThread(() -> {
                        hostMode = false;
                        setStatus("Host failed: " + e.getMessage());
                    });
                    return;
                }
            }
        }, "BluetoothServer").start();
    }

    private void closeServerSocket() {
        BluetoothServerSocket current = serverSocket;
        serverSocket = null;
        if (current != null) {
            try {
                current.close();
            } catch (IOException ignored) {
            }
        }
    }

    private boolean hasBluetoothPermissions() {
        for (String permission : requiredRuntimePermissions()) {
            if (ContextCompat.checkSelfPermission(this, permission)
                    != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void continueBluetoothAction() {
        if (!hasBluetoothPermissions()) return;
        refreshLocalBluetoothId();
        try {
            if (!bluetoothAdapter.isEnabled()) {
                if (Build.VERSION.SDK_INT >= 31 &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                                != PackageManager.PERMISSION_GRANTED) {
                    beginBluetoothAction(pendingConnect);
                    return;
                }
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
                        REQUEST_ENABLE_BT);
                return;
            }
            if (pendingConnect) {
                pendingConnect = false;
                return;
            }
            pendingScan = false;
            startDiscovery();
        } catch (SecurityException e) {
            setStatus("Bluetooth permission is required");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == HOST_PERMISSION_REQUEST_CODE) {
            if (hasHostPermissions()) continueHostMode();
            else setStatus("Bluetooth advertise permission denied");
            return;
        }
        if (requestCode != PERMISSION_REQUEST_CODE) return;
        if (hasBluetoothPermissions()) {
            if (pendingHost) {
                beginHostMode();
            } else if (pendingConnect) {
                setStatus("Select the device again to connect");
            } else {
                continueBluetoothAction();
            }
        } else {
            pendingConnect = false;
            pendingScan = false;
            setStatus("Bluetooth permission denied");
            Toast.makeText(this, "Bluetooth permissions are required", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_DISCOVERABLE) {
            if (resultCode > 0) startHostServer();
            else {
                hostMode = false;
                setStatus("Visibility was not enabled");
            }
            return;
        }
        if (requestCode == REQUEST_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                if (pendingHost) {
                    pendingHost = false;
                    continueHostMode();
                } else if (pendingConnect) {
                    setStatus("Select the device again to connect");
                    pendingConnect = false;
                } else if (pendingScan) {
                    continueBluetoothAction();
                }
            } else {
                setStatus("Bluetooth is turned off");
            }
        }
    }

    private void startDiscovery() {
        try {
            mainHandler.removeCallbacks(finishDiscovery);
            if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
            if (bleScanner != null && bleScanActive) {
                bleScanner.stopScan(bleScanCallback);
                bleScanActive = false;
            }
            devices.clear();
            pairedAddresses.clear();
            nearbyAddresses.clear();
            deviceAdapter.clear();
            Set<BluetoothDevice> paired = bluetoothAdapter.getBondedDevices();
            for (BluetoothDevice device : paired) addDevice(device, true);
            updateScanStatus();
            setStatus("Scanning for nearby devices…");
            scanActive = bluetoothAdapter.startDiscovery();

            bleScanner = bluetoothAdapter.getBluetoothLeScanner();
            if (bleScanner != null) {
                ScanSettings settings = new ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                        .build();
                bleScanner.startScan(null, settings, bleScanCallback);
                bleScanActive = true;
            }

            if (!scanActive && !bleScanActive) {
                setStatus("Could not start Bluetooth scan");
            } else {
                mainHandler.removeCallbacks(finishDiscovery);
                mainHandler.postDelayed(finishDiscovery, 15_000);
            }
        } catch (SecurityException e) {
            setStatus("Bluetooth permission is required");
        }
    }

    private void finishDiscovery() {
        closeServerSocket();
        if (bluetoothAdapter != null && hasBluetoothPermissions()) {
            try {
                if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
                if (bleScanner != null && bleScanActive) bleScanner.stopScan(bleScanCallback);
            } catch (SecurityException ignored) {
            }
        }
        scanActive = false;
        bleScanActive = false;
        setStatus(connectedThread == null ? "Scan complete" : "Connected");
    }

    private void addDevice(BluetoothDevice device) {
        addDevice(device, false);
    }

    private void addDevice(BluetoothDevice device, boolean paired) {
        try {
            String address = device.getAddress();
            if (paired) pairedAddresses.add(address);
            else nearbyAddresses.add(address);
            if (!devices.containsKey(address)) {
                String name = device.getName();
                devices.put(address, device);
                deviceAdapter.add((name == null || name.trim().isEmpty()
                        ? "Unknown device" : name) + "\n" + address);
            }
            updateScanStatus();
        } catch (SecurityException e) {
            setStatus("Bluetooth permission is required");
        }
    }

    private void updateScanStatus() {
        if (scanActive || bleScanActive) {
            setStatus("Scanning • " + nearbyAddresses.size() + " nearby, "
                    + pairedAddresses.size() + " paired");
        }
    }

    private void refreshLocalBluetoothId() {
        try {
            String name = bluetoothAdapter.getName();
            String address = bluetoothAdapter.getAddress();
            if (address == null || "02:00:00:00:00:00".equals(address)) {
                tvLocalBluetoothId.setText("Bluetooth ID: " + name
                        + " • MAC hidden by Android");
            } else {
                tvLocalBluetoothId.setText("Bluetooth ID: " + name + " • " + address);
            }
        } catch (SecurityException e) {
            tvLocalBluetoothId.setText("Bluetooth ID unavailable (permission required)");
        }
    }

    private void connectToDevice(BluetoothDevice device) {
        if (connecting || connectedThread != null) return;
        connecting = true;
        setStatus("Connecting…");
        btnScan.setEnabled(false);
        setConnectionControls(false);
        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
                if (bleScanner != null && bleScanActive) {
                    bleScanner.stopScan(bleScanCallback);
                    bleScanActive = false;
                }
                socket = device.createRfcommSocketToServiceRecord(MY_UUID);
                connectingSocket = socket;
                socket.connect();
                if (isFinishing() || isDestroyed()) {
                    socket.close();
                    return;
                }
                ConnectedThread thread = new ConnectedThread(socket, device);
                connectedThread = thread;
                thread.start();
                runOnUiThread(() -> {
                    connecting = false;
                    btnScan.setEnabled(true);
                    setConnectionControls(true);
                    setStatus("Connected to " + safeDeviceName(device));
                    appendConversation("Connected to " + safeDeviceName(device));
                });
            } catch (IOException | SecurityException e) {
                closeQuietly(socket);
                runOnUiThread(() -> {
                    connecting = false;
                    connectingSocket = null;
                    btnScan.setEnabled(true);
                    setConnectionControls(false);
                    setStatus("Connection failed: " + e.getMessage());
                });
            }
        }, "BluetoothConnect").start();
    }

    private void sendMessage() {
        String message = etMessage.getText().toString().trim();
        ConnectedThread thread = connectedThread;
        if (message.isEmpty()) return;
        if (thread == null) {
            Toast.makeText(this, "Connect to a device first", Toast.LENGTH_SHORT).show();
            return;
        }
        thread.write(message);
        appendConversation("Me: " + message);
        etMessage.setText("");
    }

    private void onMessageReceived(String message) {
        runOnUiThread(() -> appendConversation("Peer: " + message));
    }

    private void appendConversation(String message) {
        String current = tvConversation.getText().toString();
        if ("Messages will appear here after connecting.".equals(current)) current = "";
        tvConversation.setText(current.isEmpty() ? message : current + "\\n" + message);
        conversationScroll.post(() -> conversationScroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private void onConnectionLost() {
        runOnUiThread(() -> {
            connectedThread = null;
            setConnectionControls(false);
            setStatus("Connection lost");
            appendConversation("Connection lost");
        });
    }

    private void setConnectionControls(boolean connected) {
        btnSend.setEnabled(connected);
        etMessage.setEnabled(connected);
    }

    private String safeDeviceName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null ? device.getAddress() : name;
        } catch (SecurityException e) {
            return "device";
        }
    }

    private void setStatus(String status) {
        tvStatus.setText(status);
    }

    private BluetoothDevice getBluetoothDevice(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        //noinspection deprecation
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    private static void closeQuietly(BluetoothSocket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    protected void onDestroy() {
        stopDiscoveryForLifecycle();
        closeQuietly(connectingSocket);
        if (connectedThread != null) connectedThread.cancel();
        super.onDestroy();
    }

    private final class ConnectedThread extends Thread {
        private final BluetoothSocket socket;
        private final BluetoothDevice device;
        private final ExecutorService writer = Executors.newSingleThreadExecutor();
        private volatile boolean cancelled;

        ConnectedThread(BluetoothSocket socket, BluetoothDevice device) {
            super("BluetoothConnected");
            this.socket = socket;
            this.device = device;
        }

        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while (!cancelled && (line = reader.readLine()) != null) {
                    onMessageReceived(line);
                }
            } catch (IOException e) {
                if (!cancelled) onConnectionLost();
            } finally {
                writer.shutdownNow();
                closeQuietly(socket);
                if (connectedThread == this) connectedThread = null;
            }
        }

        void write(String message) {
            writer.execute(() -> {
                try {
                    OutputStream output = socket.getOutputStream();
                    output.write((message + "\n").getBytes(StandardCharsets.UTF_8));
                    output.flush();
                } catch (IOException e) {
                    onConnectionLost();
                }
            });
        }

        void cancel() {
            cancelled = true;
            writer.shutdownNow();
            closeQuietly(socket);
        }
    }
}
