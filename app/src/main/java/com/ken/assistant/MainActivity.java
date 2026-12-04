package com.ken.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Matrix;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.service.voice.VoiceInteractionService;
import android.provider.AlarmClock;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity implements RecognitionListener {
    private static final String TAG = "KenMainActivity";
    public static final String EXTRA_START_LISTENING =
            "com.ken.assistant.extra.START_LISTENING";
    public static final String EXTRA_REQUEST_ASSISTANT_ROLE =
            "com.ken.assistant.extra.REQUEST_ASSISTANT_ROLE";
    private static final int PERMISSION_REQUEST = 100;
    private static final int ASSISTANT_ROLE_REQUEST = 102;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 103;
    private static final int CAMERA_PERMISSION_REQUEST = 104;
    private static final long LISTENING_TIMEOUT_MS = 12_000L;
    private static final String[] REQUIRED_PERMISSIONS = {
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
    };

    private TextView statusView;
    private Button listenButton;
    private Button assistantButton;
    private Button wakeWordButton;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean listenAfterPermission;
    private CommandProcessor.Command pendingPermissionCommand;
    private SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable listeningTimeout = () -> {
        if (speechRecognizer != null) {
            speechRecognizer.cancel();
        }
        listenButton.setEnabled(true);
        setStatus("I didn't hear a command. Tap to try again.");
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        preferences = getSharedPreferences("ken_preferences", MODE_PRIVATE);
        setContentView(createInterface());
        initializeTextToSpeech();
        initializeSpeechRecognizer();
        handleLaunchIntent(getIntent());
    }

    private View createInterface() {
        int padding = dp(24);
        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Color.BLACK);

        ImageView background = new ImageView(this);
        background.setImageResource(R.drawable.kentechx1);
        background.setScaleType(ImageView.ScaleType.MATRIX);
        background.setContentDescription("KenTechX background");
        background.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        alignBackgroundToRight(background));
        page.addView(
                background,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        View dimOverlay = new View(this);
        dimOverlay.setBackgroundColor(Color.argb(145, 0, 0, 0));
        page.addView(
                dimOverlay,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(padding, padding, padding, padding);
        root.setBackgroundColor(Color.TRANSPARENT);
        page.addView(
                root,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText("KEN");
        title.setTextColor(Color.WHITE);
        title.setTextSize(42);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Your personal voice assistant");
        subtitle.setTextColor(Color.rgb(185, 181, 220));
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, matchWrap());

        root.addView(space(36));

        listenButton = new Button(this);
        listenButton.setText("Tap to speak");
        listenButton.setTextSize(20);
        listenButton.setAllCaps(false);
        listenButton.setMinHeight(dp(64));
        listenButton.setOnClickListener(view -> requestListening());
        root.addView(listenButton, matchWrap());

        root.addView(space(18));

        assistantButton = new Button(this);
        assistantButton.setText("Use Ken as phone assistant");
        assistantButton.setAllCaps(false);
        assistantButton.setOnClickListener(view -> requestAssistantRole());
        root.addView(assistantButton, matchWrap());

        root.addView(space(18));

        wakeWordButton = new Button(this);
        wakeWordButton.setText("\"Hey Ken\" paused — use assistant gesture");
        wakeWordButton.setAllCaps(false);
        wakeWordButton.setEnabled(false);
        root.addView(wakeWordButton, matchWrap());

        root.addView(space(18));

        statusView = new TextView(this);
        statusView.setText(
                "Try: “Open WhatsApp”, “Turn on the flashlight”, “Set an alarm for 7 AM”, "
                        + "“Remind me in 10 minutes to drink water”, or "
                        + "“Text Blinks saying hello”");
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(17);
        statusView.setGravity(Gravity.CENTER);
        statusView.setLineSpacing(0, 1.2f);
        root.addView(statusView, matchWrap());

        root.addView(space(30));

        Button aliasButton = new Button(this);
        aliasButton.setText("Add a contact alias");
        aliasButton.setAllCaps(false);
        aliasButton.setOnClickListener(view -> showAliasDialog());
        root.addView(aliasButton, matchWrap());

        TextView aliasHelp = new TextView(this);
        aliasHelp.setText(
                "Example: map “my girlfriend” to the exact name saved in your contacts.");
        aliasHelp.setTextColor(Color.rgb(170, 170, 180));
        aliasHelp.setTextSize(14);
        aliasHelp.setGravity(Gravity.CENTER);
        aliasHelp.setPadding(0, dp(10), 0, 0);
        root.addView(aliasHelp, matchWrap());

        return page;
    }

    private void alignBackgroundToRight(ImageView background) {
        if (background.getDrawable() == null
                || background.getWidth() == 0
                || background.getHeight() == 0) {
            return;
        }
        float drawableWidth = background.getDrawable().getIntrinsicWidth();
        float drawableHeight = background.getDrawable().getIntrinsicHeight();
        float scale = Math.max(
                background.getWidth() / drawableWidth,
                background.getHeight() / drawableHeight);
        float translateX = background.getWidth() - drawableWidth * scale;
        float translateY = (background.getHeight() - drawableHeight * scale) / 2f;
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(translateX, translateY);
        background.setImageMatrix(matrix);
    }

    private void initializeTextToSpeech() {
        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = textToSpeech.setLanguage(Locale.getDefault());
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    private void initializeSpeechRecognizer() {
        try {
            speechRecognizer = OfflineSpeechRecognizer.create(this);
            speechRecognizer.setRecognitionListener(this);
        } catch (Exception exception) {
            speechRecognizer = null;
            setStatus("Offline speech recognition isn't available on this phone.");
            listenButton.setEnabled(false);
        }
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        if (intent.getBooleanExtra(EXTRA_START_LISTENING, false)) {
            intent.removeExtra(EXTRA_START_LISTENING);
            handler.postDelayed(this::requestListening, 500);
        }
        if (intent.getBooleanExtra(EXTRA_REQUEST_ASSISTANT_ROLE, false)) {
            intent.removeExtra(EXTRA_REQUEST_ASSISTANT_ROLE);
            handler.postDelayed(this::requestAssistantRole, 400);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAssistantButton();
        updateWakeWordButton();
    }

    private void toggleWakeWord() {
        if (HeyKenService.isRunning()) {
            stopService(new Intent(this, HeyKenService.class)
                    .setAction(HeyKenService.ACTION_STOP));
            wakeWordButton.setText("Enable \"Hey Ken\"");
            setStatus("\"Hey Ken\" listening is off.");
            return;
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            listenAfterPermission = false;
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST);
            setStatus("Allow microphone access, then tap Enable \"Hey Ken\" again.");
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST);
            return;
        }

        startWakeWordService();
    }

    private void startWakeWordService() {
        Intent serviceIntent = new Intent(this, HeyKenService.class)
                .setAction(HeyKenService.ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
        wakeWordButton.setText("Disable \"Hey Ken\"");
        setStatus("Wake mode is on. You can leave Ken and say \"Hey Ken\".");
    }

    private void updateWakeWordButton() {
        if (wakeWordButton != null) {
            wakeWordButton.setText("\"Hey Ken\" paused — use assistant gesture");
            wakeWordButton.setEnabled(false);
        }
    }

    private void requestAssistantRole() {
        RoleManager roleManager = getSystemService(RoleManager.class);
        if (roleManager == null
                || !roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            setStatus("This phone doesn't expose the Android assistant role.");
            return;
        }
        if (roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            setStatus("Ken is already your phone assistant.");
            updateAssistantButton();
            return;
        }
        startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),
                ASSISTANT_ROLE_REQUEST);
    }

    private void updateAssistantButton() {
        if (assistantButton == null) {
            return;
        }
        ComponentName service =
                new ComponentName(this, KenVoiceInteractionService.class);
        boolean active = VoiceInteractionService.isActiveService(this, service);
        assistantButton.setText(
                active ? "Ken is your phone assistant" : "Use Ken as phone assistant");
        assistantButton.setEnabled(!active);
    }

    private void requestListening() {
        if (!hasAllPermissions()) {
            listenAfterPermission = true;
            requestPermissions(REQUIRED_PERMISSIONS, PERMISSION_REQUEST);
            return;
        }
        beginListening();
    }

    private boolean hasAllPermissions() {
        for (String permission : REQUIRED_PERMISSIONS) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void beginListening() {
        if (speechRecognizer == null) {
            setStatus("Offline speech recognition isn't available on this phone.");
            return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        setStatus("Listening offline…");
        listenButton.setEnabled(false);
        try {
            handler.removeCallbacks(listeningTimeout);
            handler.postDelayed(listeningTimeout, LISTENING_TIMEOUT_MS);
            speechRecognizer.startListening(intent);
        } catch (RuntimeException exception) {
            handler.removeCallbacks(listeningTimeout);
            listenButton.setEnabled(true);
            setStatus("Offline speech couldn't start. Tap to try again.");
        }
    }

    private void handleSpokenCommand(String spokenText) {
        Log.i(TAG, "Recognized command: " + spokenText);
        setStatus("You said: “" + spokenText + "”");
        CommandProcessor.Command command = CommandProcessor.parse(spokenText);
        Log.i(TAG, "Parsed command type: " + command.type);
        switch (command.type) {
            case TIME:
                String time = DateFormat.getTimeFormat(this).format(new Date());
                respond("The time is " + time + ".");
                break;
            case DATE:
                String date = DateFormat.getLongDateFormat(this).format(new Date());
                respond("Today is " + date + ".");
                break;
            case CALL:
                callContact(command.argument);
                break;
            case OPEN_APP:
                openApp(command.argument);
                break;
            case FLASHLIGHT:
                requestFlashlight(command);
                break;
            case ALARM:
                createAlarm(command);
                break;
            case REMINDER:
                createReminder(command);
                break;
            case SEND_TEXT:
                composeTextMessage(command);
                break;
            case SEND_WHATSAPP:
                composeWhatsAppMessage(command);
                break;
            default:
                respond(
                        "I don't know that command yet. Try opening an app, controlling the "
                                + "flashlight, setting an alarm, making a reminder, or messaging a contact.");
                break;
        }
    }

    private void openApp(String appName) {
        try {
            AppLauncher.Result result = AppLauncher.launch(this, appName);
            if (result.launched) {
                speak("Opening " + result.label + ".");
            } else {
                respond("I couldn't find one clear app matching " + appName + ".");
            }
        } catch (ActivityNotFoundException exception) {
            respond("I couldn't open " + appName + ".");
        }
    }

    private void requestFlashlight(CommandProcessor.Command command) {
        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            pendingPermissionCommand = command;
            requestPermissions(
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_REQUEST);
            return;
        }
        setFlashlight(command.enabled);
    }

    private void setFlashlight(boolean enabled) {
        CameraManager cameraManager = getSystemService(CameraManager.class);
        if (cameraManager == null) {
            respond("This phone doesn't expose flashlight control.");
            return;
        }
        try {
            for (String cameraId : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics =
                        cameraManager.getCameraCharacteristics(cameraId);
                Boolean hasFlash = characteristics.get(
                        CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = characteristics.get(
                        CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)
                        && (lensFacing == null
                                || lensFacing == CameraCharacteristics.LENS_FACING_BACK)) {
                    cameraManager.setTorchMode(cameraId, enabled);
                    respond(enabled ? "Flashlight on." : "Flashlight off.");
                    return;
                }
            }
            respond("I couldn't find a flashlight on this phone.");
        } catch (CameraAccessException | IllegalArgumentException exception) {
            respond("The flashlight is busy or unavailable right now.");
        }
    }

    private void createAlarm(CommandProcessor.Command command) {
        Intent alarmIntent = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, command.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, command.argument)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (alarmIntent.resolveActivity(getPackageManager()) == null) {
            respond("I couldn't find an alarm clock app.");
            return;
        }
        String time = String.format(
                Locale.getDefault(),
                "%02d:%02d",
                command.hour,
                command.minute);
        respond("Setting an alarm for " + time + ".");
        startActivity(alarmIntent);
        handler.postDelayed(() -> {
            Intent showAlarms = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            if (showAlarms.resolveActivity(getPackageManager()) != null) {
                startActivity(showAlarms);
            }
        }, 700L);
    }

    private void createReminder(CommandProcessor.Command command) {
        if (ReminderScheduler.schedule(
                this,
                command.argument,
                command.triggerAtMillis)) {
            String time = java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.MEDIUM,
                    java.text.DateFormat.SHORT,
                    Locale.getDefault()).format(new Date(command.triggerAtMillis));
            respond("I'll remind you to " + command.argument + " at " + time + ".");
        } else {
            respond("I couldn't schedule that reminder.");
        }
    }

    private void composeTextMessage(CommandProcessor.Command command) {
        ContactResolver.Result result = findMessageRecipient(command.argument);
        if (result == null) {
            return;
        }
        Intent messageIntent = new Intent(
                Intent.ACTION_SENDTO,
                Uri.parse("smsto:" + Uri.encode(result.phoneNumber)));
        if (!command.message.isEmpty()) {
            messageIntent.putExtra("sms_body", command.message);
        }
        if (messageIntent.resolveActivity(getPackageManager()) == null) {
            respond("I couldn't find a text messaging app.");
            return;
        }
        respond("Opening a text to " + result.displayName
                + ". Review it, then tap Send.");
        startActivity(messageIntent);
    }

    private void composeWhatsAppMessage(CommandProcessor.Command command) {
        ContactResolver.Result result = findMessageRecipient(command.argument);
        if (result == null) {
            return;
        }

        String countryIso = "";
        TelephonyManager telephonyManager = getSystemService(TelephonyManager.class);
        if (telephonyManager != null) {
            countryIso = telephonyManager.getNetworkCountryIso();
        }
        if (countryIso == null || countryIso.isEmpty()) {
            countryIso = Locale.getDefault().getCountry();
        }
        String international = PhoneNumberUtils.formatNumberToE164(
                result.phoneNumber,
                countryIso == null ? "" : countryIso.toUpperCase(Locale.ROOT));
        if (international == null && result.phoneNumber.trim().startsWith("+")) {
            international = result.phoneNumber;
        }
        if (international == null) {
            respond("WhatsApp needs " + result.displayName
                    + "'s number saved with a country code.");
            return;
        }

        String whatsappPackage = installedPackage("com.whatsapp")
                ? "com.whatsapp"
                : installedPackage("com.whatsapp.w4b")
                        ? "com.whatsapp.w4b"
                        : null;
        if (whatsappPackage == null) {
            respond("WhatsApp isn't installed.");
            return;
        }

        Uri.Builder link = new Uri.Builder()
                .scheme("https")
                .authority("wa.me")
                .appendPath(international.replaceAll("[^0-9]", ""));
        if (!command.message.isEmpty()) {
            link.appendQueryParameter("text", command.message);
        }
        Intent whatsappIntent = new Intent(Intent.ACTION_VIEW, link.build())
                .setPackage(whatsappPackage);
        if (whatsappIntent.resolveActivity(getPackageManager()) == null) {
            respond("I couldn't open that WhatsApp chat.");
            return;
        }
        respond("Opening WhatsApp for " + result.displayName
                + ". Review the message, then tap Send.");
        startActivity(whatsappIntent);
    }

    private ContactResolver.Result findMessageRecipient(String spokenName) {
        String aliasKey = "alias_" + CommandProcessor.normalize(spokenName);
        String contactName = preferences.getString(aliasKey, spokenName);
        ContactResolver.Result result =
                ContactResolver.find(getContentResolver(), contactName);
        if (result.status == ContactResolver.Status.NOT_FOUND) {
            respond("I couldn't find " + contactName + " in your contacts.");
            return null;
        }
        if (result.status == ContactResolver.Status.AMBIGUOUS) {
            respond("I found more than one matching contact. Please say the full contact name.");
            return null;
        }
        return result;
    }

    private boolean installedPackage(String packageName) {
        try {
            getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException exception) {
            return false;
        }
    }

    private void callContact(String spokenName) {
        String aliasKey = "alias_" + CommandProcessor.normalize(spokenName);
        String contactName = preferences.getString(aliasKey, spokenName);
        ContactResolver.Result result =
                ContactResolver.find(getContentResolver(), contactName);

        if (result.status == ContactResolver.Status.NOT_FOUND) {
            respond("I couldn't find " + contactName + " in your contacts.");
            return;
        }
        if (result.status == ContactResolver.Status.AMBIGUOUS) {
            respond("I found more than one matching contact. Please say the full contact name.");
            return;
        }

        String message;
        if (result.approximateMatch) {
            message = "I matched that to " + result.displayName
                    + ". Calling " + result.displayName + ".";
        } else {
            message = "Calling " + result.displayName + ".";
        }
        setStatus(message);
        speak(message);
        Intent callIntent = new Intent(
                Intent.ACTION_CALL,
                Uri.parse("tel:" + Uri.encode(result.phoneNumber)));
        try {
            startActivity(callIntent);
        } catch (SecurityException exception) {
            respond("Phone permission is required before I can place the call.");
        } catch (ActivityNotFoundException exception) {
            Intent dialIntent = new Intent(
                    Intent.ACTION_DIAL,
                    Uri.parse("tel:" + Uri.encode(result.phoneNumber)));
            startActivity(dialIntent);
        }
    }

    private void showAliasDialog() {
        int padding = dp(20);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padding, dp(8), padding, 0);

        EditText aliasInput = new EditText(this);
        aliasInput.setHint("Alias, e.g. my girlfriend");
        aliasInput.setSingleLine(true);
        content.addView(aliasInput, matchWrap());

        EditText contactInput = new EditText(this);
        contactInput.setHint("Exact contact name");
        contactInput.setSingleLine(true);
        content.addView(contactInput, matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add contact alias")
                .setView(content)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();

        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    String alias = CommandProcessor.normalize(aliasInput.getText().toString());
                    String contact = contactInput.getText().toString().trim();
                    if (alias.isEmpty() || contact.isEmpty()) {
                        Toast.makeText(
                                this,
                                "Enter both an alias and a contact name.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    preferences.edit().putString("alias_" + alias, contact).apply();
                    String message = "Saved “" + alias + "” as " + contact + ".";
                    setStatus(message);
                    speak(message);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void respond(String message) {
        setStatus(message);
        speak(message);
    }

    private void speak(String message) {
        if (ttsReady) {
            textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null, "ken_response");
        }
    }

    private void setStatus(String message) {
        statusView.setText(message);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
        int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            CommandProcessor.Command command = pendingPermissionCommand;
            pendingPermissionCommand = null;
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && command != null) {
                setFlashlight(command.enabled);
            } else {
                setStatus("Camera permission is needed to control the flashlight.");
            }
            return;
        }
        if (requestCode != PERMISSION_REQUEST) {
            if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
                if (grantResults.length > 0
                        && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    startWakeWordService();
                } else {
                    setStatus(
                            "Notification access is needed to show when \"Hey Ken\" is listening.");
                }
            }
            return;
        }

        if (hasAllPermissions()) {
            setStatus("Permissions granted. Ken is ready.");
            if (listenAfterPermission) {
                listenAfterPermission = false;
                beginListening();
            }
        } else {
            listenAfterPermission = false;
            setStatus(
                    "Ken needs microphone, contacts, and phone permissions for these commands.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != ASSISTANT_ROLE_REQUEST) {
            return;
        }
        updateAssistantButton();
        if (resultCode == RESULT_OK) {
            respond("Ken is now your phone assistant. Use your assistant shortcut to call me.");
        } else {
            setStatus("Assistant selection was cancelled.");
        }
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
        setStatus("Listening offline…");
    }

    @Override
    public void onBeginningOfSpeech() {
        setStatus("I can hear you…");
    }

    @Override
    public void onRmsChanged(float rmsdB) {
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
        setStatus("Thinking…");
    }

    @Override
    public void onError(int error) {
        handler.removeCallbacks(listeningTimeout);
        listenButton.setEnabled(true);
        String message;
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                message = "I didn't catch that. Tap to try again.";
                break;
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                message = "I didn't hear anything. Tap to try again.";
                break;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                message = "Offline English recognition isn't downloaded. Error " + error + ".";
                break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                message = "The microphone is busy. Wait a moment and try again.";
                break;
            default:
                message = "Speech recognition stopped with error " + error + ". Tap to retry.";
                break;
        }
        setStatus(message);
    }

    @Override
    public void onResults(Bundle results) {
        handler.removeCallbacks(listeningTimeout);
        listenButton.setEnabled(true);
        ArrayList<String> matches =
                results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) {
            setStatus("I didn't catch that. Please try again.");
            return;
        }
        Log.i(TAG, "Speech alternatives: " + matches);
        String selected = selectRecognitionAlternative(matches);
        if (selected != null) {
            Log.i(TAG, "Selected alternative: " + selected);
            handleSpokenCommand(selected);
        }
    }

    private String selectRecognitionAlternative(ArrayList<String> matches) {
        String firstRecognizedCommand = null;
        Map<String, String> contactMatches = new LinkedHashMap<>();

        for (String alternative : matches) {
            CommandProcessor.Command command = CommandProcessor.parse(alternative);
            if (command.type == CommandProcessor.Type.UNKNOWN) {
                continue;
            }
            if (firstRecognizedCommand == null) {
                firstRecognizedCommand = alternative;
            }
            if (command.type != CommandProcessor.Type.CALL
                    && command.type != CommandProcessor.Type.SEND_TEXT
                    && command.type != CommandProcessor.Type.SEND_WHATSAPP) {
                continue;
            }

            String aliasKey = "alias_" + CommandProcessor.normalize(command.argument);
            String contactName = preferences.getString(aliasKey, command.argument);
            ContactResolver.Result result =
                    ContactResolver.find(getContentResolver(), contactName);
            if (result.status == ContactResolver.Status.FOUND) {
                contactMatches.putIfAbsent(result.phoneNumber, alternative);
            }
        }

        if (contactMatches.size() == 1) {
            return contactMatches.values().iterator().next();
        }
        if (contactMatches.size() > 1) {
            respond(
                    "I heard more than one possible contact. Please say the full saved name or use an alias.");
            return null;
        }
        return firstRecognizedCommand != null
                ? firstRecognizedCommand
                : matches.get(0);
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        ArrayList<String> matches =
                partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty()) {
            setStatus("Heard: “" + matches.get(0) + "”");
        }
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(listeningTimeout);
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
        }
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private Space space(int heightDp) {
        Space space = new Space(this);
        space.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return space;
    }
}
