package dev.archivo.plus;

import java.util.List;

final class ArchiveCategories {
    static final String UNCATEGORIZED = "uncategorized";
    static final List<String> CLASSIFIED = List.of("idea", "music", "movie_tv", "article", "topic", "other");
    static final List<String> ALL = List.of(UNCATEGORIZED, "idea", "music", "movie_tv", "article", "topic", "other");

    static String label(String category) {
        switch (category) {
            case "idea": return "Idea";
            case "music": return "Music";
            case "movie_tv": return "Movie & TV";
            case "article": return "Article";
            case "topic": return "Topic";
            case "other": return "Other";
            default: return "Uncategorized";
        }
    }

    private ArchiveCategories() {}
}
