package com.taimoor.fileupload.repository;

import com.taimoor.fileupload.model.StoredFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredFileRepository extends JpaRepository<StoredFile, String> {

    /** Newest uploads first, optionally filtered by content-type prefix. */
    Page<StoredFile> findByContentTypeStartingWith(String contentTypePrefix, Pageable pageable);
}
