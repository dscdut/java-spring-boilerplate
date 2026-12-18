import jdk.jfr.consumer.RecordingFile;

// Run with JDK 25 on the mixed workload recordings and the matching login timestamps.
record Interval(long start, long duration) {
    long overlap(Interval other) {
        long end = Math.min(start + duration, other.start + other.duration);
        return Math.max(0, end - Math.max(start, other.start));
    }
}

void main(String[] args) throws IOException {
    if (args.length == 0) {
        throw new IllegalArgumentException("Expected at least one mixed workload JFR file");
    }
    for (String file : args) {
        var pauses = new ArrayList<Interval>();
        try (var recording = new RecordingFile(Path.of(file))) {
            while (recording.hasMoreEvents()) {
                var event = recording.readEvent();
                if (event.getEventType().getName().equals("jdk.GCPhasePause")) {
                    long start = Duration.between(Instant.EPOCH, event.getStartTime()).toNanos();
                    pauses.add(new Interval(start, event.getDuration().toNanos()));
                }
            }
        }

        var logins = new ArrayList<Interval>();
        var lines = Files.readAllLines(Path.of(file.replaceFirst("\\.jfr$", ".csv")));
        for (String line : lines.subList(1, lines.size())) {
            var fields = line.split(",");
            logins.add(new Interval(Long.parseLong(fields[0]), Long.parseLong(fields[1])));
        }
        if (logins.size() != 1000) {
            throw new IllegalArgumentException("Expected 1,000 measured logins for " + file);
        }
        logins.sort(Comparator.comparingLong(Interval::duration).reversed());
        var slowest = logins.stream().limit(10).mapToLong(login ->
            pauses.stream().mapToLong(login::overlap).sum()
        ).filter(ns -> ns > 0).summaryStatistics();
        // For 1,000 samples the nearest-rank p99 is the eleventh largest observation.
        long p99Overlap = pauses.stream().mapToLong(logins.get(10)::overlap).sum();
        var durations = pauses.stream().mapToLong(Interval::duration).summaryStatistics();
        System.out.printf(Locale.ROOT,
            "%s pauses=%d total_ms=%.3f max_ms=%.3f p99_overlap_ms=%.3f "
                + "slowest_overlap=%d/10 max_overlap_ms=%.3f%n",
            file, pauses.size(), durations.getSum() / 1e6, Math.max(0, durations.getMax()) / 1e6,
            p99Overlap / 1e6, slowest.getCount(), Math.max(0, slowest.getMax()) / 1e6);
    }
}
