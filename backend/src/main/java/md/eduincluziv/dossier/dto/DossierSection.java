package md.eduincluziv.dossier.dto;

import java.util.List;

public record DossierSection<T>(List<T> items, int page, int size, long totalItems, boolean hasMore) {
    public DossierSection { items = List.copyOf(items); }
}
