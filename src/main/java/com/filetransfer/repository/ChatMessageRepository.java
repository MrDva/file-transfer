package com.filetransfer.repository;

import com.filetransfer.model.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("SELECT m FROM ChatMessage m WHERE m.targetDeviceId IS NULL ORDER BY m.createdAt DESC")
    List<ChatMessage> findPublicMessages(Pageable pageable);

    @Query("SELECT m FROM ChatMessage m WHERE m.messageType = 'private' " +
           "AND ((m.senderDeviceId = :device1 AND m.targetDeviceId = :device2) " +
           "OR (m.senderDeviceId = :device2 AND m.targetDeviceId = :device1)) " +
           "ORDER BY m.createdAt DESC")
    List<ChatMessage> findPrivateMessagesBetween(@Param("device1") String device1,
                                                  @Param("device2") String device2,
                                                  Pageable pageable);
}
