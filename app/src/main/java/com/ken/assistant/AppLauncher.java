package com.ken.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Telephony;

import java.util.List;
import java.util.Locale;

final class AppLauncher {
    static final class Result {
        final boolean launched;
        final String label;

        Result(boolean launched, String label) {
            this.launched = launched;
            this.label = label;
        }
    }

    private AppLauncher() {
    }

    static Result launch(Context context, String spokenName) {
        String requested = normalize(spokenName);
        PackageManager packageManager = context.getPackageManager();

        if (requested.equals("messages")
                || requested.equals("messaging")
                || requested.equals("texts")) {
            String defaultSms = Telephony.Sms.getDefaultSmsPackage(context);
            if (defaultSms != null) {
                Intent launchIntent = packageManager.getLaunchIntentForPackage(defaultSms);
                if (launchIntent != null) {
                    context.startActivity(launchIntent);
                    return new Result(true, "Messages");
                }
            }
        }

        Intent launcherQuery = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> activities =
                packageManager.queryIntentActivities(launcherQuery, 0);

        ResolveInfo best = null;
        int bestScore = Integer.MIN_VALUE;
        boolean tied = false;
        for (ResolveInfo activity : activities) {
            String label = activity.loadLabel(packageManager).toString();
            String normalizedLabel = normalize(label);
            int score = score(requested, normalizedLabel);
            if (score > bestScore) {
                best = activity;
                bestScore = score;
                tied = false;
            } else if (score == bestScore
                    && score > 0
                    && best != null
                    && !best.activityInfo.packageName.equals(
                            activity.activityInfo.packageName)) {
                tied = true;
            }
        }

        if (best == null || bestScore < 70 || tied) {
            return new Result(false, spokenName);
        }

        Intent launchIntent = packageManager.getLaunchIntentForPackage(
                best.activityInfo.packageName);
        if (launchIntent == null) {
            return new Result(false, spokenName);
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(launchIntent);
        return new Result(
                true,
                best.loadLabel(packageManager).toString());
    }

    private static int score(String requested, String label) {
        if (requested.equals(label)) {
            return 100;
        }
        if (label.startsWith(requested) || requested.startsWith(label)) {
            return 90;
        }
        if (label.contains(requested) || requested.contains(label)) {
            return 82;
        }
        int distance = editDistance(requested, label);
        if (distance <= 1) {
            return 78;
        }
        if (distance == 2 && requested.length() >= 5) {
            return 72;
        }
        return 0;
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("\\bapp\\b", " ")
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static int editDistance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int index = 0; index <= right.length(); index++) {
            previous[index] = index;
        }
        for (int leftIndex = 1; leftIndex <= left.length(); leftIndex++) {
            current[0] = leftIndex;
            for (int rightIndex = 1; rightIndex <= right.length(); rightIndex++) {
                int cost = left.charAt(leftIndex - 1) == right.charAt(rightIndex - 1)
                        ? 0
                        : 1;
                current[rightIndex] = Math.min(
                        Math.min(
                                current[rightIndex - 1] + 1,
                                previous[rightIndex] + 1),
                        previous[rightIndex - 1] + cost);
            }
            int[] temporary = previous;
            previous = current;
            current = temporary;
        }
        return previous[right.length()];
    }
}
