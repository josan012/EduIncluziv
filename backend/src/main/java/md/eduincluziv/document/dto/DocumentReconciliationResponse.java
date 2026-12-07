package md.eduincluziv.document.dto;

public record DocumentReconciliationResponse(int orphanFilesDeleted, int orphanDeleteFailures,
                                              int orphanFilesDeferred, int staleTemporaryFilesDeleted,
                                              int recordsMarkedMissing) { }
