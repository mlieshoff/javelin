package javelin;

record Exchange(String method, String url, int status, double milliseconds,
                String requestHeaders, String responseHeaders, String timings) {
}
