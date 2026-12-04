package com.ken.assistant;

import android.content.ContentResolver;
import android.database.Cursor;
import android.provider.ContactsContract;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class ContactResolver {
    enum Status {
        FOUND,
        NOT_FOUND,
        AMBIGUOUS
    }

    static final class Result {
        final Status status;
        final String displayName;
        final String phoneNumber;
        final boolean approximateMatch;

        Result(
                Status status,
                String displayName,
                String phoneNumber,
                boolean approximateMatch) {
            this.status = status;
            this.displayName = displayName;
            this.phoneNumber = phoneNumber;
            this.approximateMatch = approximateMatch;
        }
    }

    private static final class Candidate {
        final String displayName;
        final String phoneNumber;
        final int score;

        Candidate(String displayName, String phoneNumber, int score) {
            this.displayName = displayName;
            this.phoneNumber = phoneNumber;
            this.score = score;
        }
    }

    private ContactResolver() {
    }

    static Result find(ContentResolver resolver, String requestedName) {
        String requested = requestedName.trim();
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.TYPE
        };

        Map<String, Candidate> contacts = new LinkedHashMap<>();

        try (Cursor cursor = resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            if (cursor == null) {
                return new Result(Status.NOT_FOUND, "", "", false);
            }

            int nameColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
            int numberColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.NUMBER);
            int primaryColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.IS_PRIMARY);
            int superPrimaryColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY);
            int typeColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.TYPE);

            while (cursor.moveToNext()) {
                String displayName = cursor.getString(nameColumn);
                String number = cursor.getString(numberColumn);
                if (displayName == null || number == null || number.trim().isEmpty()) {
                    continue;
                }

                int score = 0;
                if (cursor.getInt(superPrimaryColumn) == 1) {
                    score += 100;
                }
                if (cursor.getInt(primaryColumn) == 1) {
                    score += 50;
                }
                if (cursor.getInt(typeColumn)
                        == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) {
                    score += 10;
                }

                Candidate candidate = new Candidate(displayName, number, score);
                String key = compactName(displayName);
                putBest(contacts, key, candidate);
            }
        }

        if (contacts.isEmpty()) {
            return new Result(Status.NOT_FOUND, "", "", false);
        }

        int bestMatchScore = Integer.MAX_VALUE;
        Map<String, Candidate> bestMatches = new LinkedHashMap<>();
        for (Map.Entry<String, Candidate> entry : contacts.entrySet()) {
            Candidate candidate = entry.getValue();
            int matchScore = nameMatchScore(requested, candidate.displayName);
            if (matchScore < bestMatchScore) {
                bestMatchScore = matchScore;
                bestMatches.clear();
                bestMatches.put(entry.getKey(), candidate);
            } else if (matchScore == bestMatchScore && matchScore < Integer.MAX_VALUE) {
                bestMatches.put(entry.getKey(), candidate);
            }
        }

        if (bestMatches.isEmpty() || bestMatchScore == Integer.MAX_VALUE) {
            return new Result(Status.NOT_FOUND, "", "", false);
        }
        if (bestMatches.size() > 1) {
            return new Result(Status.AMBIGUOUS, "", "", false);
        }

        Candidate match = bestMatches.values().iterator().next();
        return new Result(
                Status.FOUND,
                match.displayName,
                match.phoneNumber,
                bestMatchScore > 1);
    }

    private static int nameMatchScore(String requestedName, String displayName) {
        String requested = normalizedName(requestedName);
        String display = normalizedName(displayName);
        if (requested.equals(display)) {
            return 0;
        }

        String compactRequested = compactName(requestedName);
        String compactDisplay = compactName(displayName);
        if (compactRequested.equals(compactDisplay)) {
            return 1;
        }

        if (display.contains(requested)
                || requested.contains(display)
                || compactDisplay.contains(compactRequested)
                || compactRequested.contains(compactDisplay)) {
            return 2 + Math.abs(compactDisplay.length() - compactRequested.length());
        }

        String requestedPhonetic = phoneticName(requestedName);
        String displayPhonetic = phoneticName(displayName);
        if (!requestedPhonetic.isEmpty() && requestedPhonetic.equals(displayPhonetic)) {
            return 10;
        }

        int maximumDistance;
        int longestLength = Math.max(compactRequested.length(), compactDisplay.length());
        if (longestLength <= 5) {
            maximumDistance = 1;
        } else if (longestLength <= 10) {
            maximumDistance = 2;
        } else {
            maximumDistance = 3;
        }

        int distance = editDistance(compactRequested, compactDisplay);
        if (distance <= maximumDistance) {
            return 20 + distance;
        }
        return Integer.MAX_VALUE;
    }

    private static String normalizedName(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String compactName(String value) {
        return normalizedName(value).replace(" ", "");
    }

    private static String phoneticName(String value) {
        String normalized = normalizedName(value);
        if (normalized.isEmpty()) {
            return "";
        }

        StringBuilder result = new StringBuilder();
        for (String token : normalized.split(" ")) {
            if (!token.isEmpty()) {
                result.append(soundex(token));
            }
        }
        return result.toString();
    }

    private static String soundex(String token) {
        String letters = token.replaceAll("[^a-z]", "");
        if (letters.isEmpty()) {
            return "";
        }

        StringBuilder result = new StringBuilder();
        result.append(Character.toUpperCase(letters.charAt(0)));
        char previousCode = soundexCode(letters.charAt(0));

        for (int index = 1; index < letters.length() && result.length() < 4; index++) {
            char code = soundexCode(letters.charAt(index));
            if (code == '0') {
                previousCode = '0';
            } else if (code != previousCode) {
                result.append(code);
                previousCode = code;
            }
        }

        while (result.length() < 4) {
            result.append('0');
        }
        return result.toString();
    }

    private static char soundexCode(char letter) {
        switch (letter) {
            case 'b':
            case 'f':
            case 'p':
            case 'v':
                return '1';
            case 'c':
            case 'g':
            case 'j':
            case 'k':
            case 'q':
            case 's':
            case 'x':
            case 'z':
                return '2';
            case 'd':
            case 't':
                return '3';
            case 'l':
                return '4';
            case 'm':
            case 'n':
                return '5';
            case 'r':
                return '6';
            default:
                return '0';
        }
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
                int replacementCost =
                        left.charAt(leftIndex - 1) == right.charAt(rightIndex - 1) ? 0 : 1;
                current[rightIndex] = Math.min(
                        Math.min(
                                current[rightIndex - 1] + 1,
                                previous[rightIndex] + 1),
                        previous[rightIndex - 1] + replacementCost);
            }
            int[] temporary = previous;
            previous = current;
            current = temporary;
        }
        return previous[right.length()];
    }

    private static void putBest(
            Map<String, Candidate> candidates,
            String key,
            Candidate candidate) {
        Candidate current = candidates.get(key);
        if (current == null || candidate.score > current.score) {
            candidates.put(key, candidate);
        }
    }
}
