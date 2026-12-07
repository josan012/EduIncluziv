package md.eduincluziv.document.dto;

import java.io.InputStream;

public record DocumentDownload(InputStream content, String filename, String mediaType, long fileSize) { }
