package com.filetransfer.repository;

import com.filetransfer.model.FileMeta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FileMetaRepository extends JpaRepository<FileMeta, String> {

    List<FileMeta> findByIsPrivateFalseOrderByCreatedAtDesc();

    Optional<FileMeta> findByShareCode(String shareCode);

    List<FileMeta> findBySourceOrderByCreatedAtDesc(String source);

    List<FileMeta> findAllByOrderByCreatedAtDesc();
}
