package com.example.banking.api.mapper;

import com.example.banking.api.dto.TransferResponse;
import com.example.banking.dao.entity.Transfer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = BankingMapperConfig.class)
public interface TransferMapper {

    @Mapping(target = "id", source = "transfer.id")
    @Mapping(target = "fromUserId", source = "transfer.fromUserId")
    @Mapping(target = "toUserId", source = "transfer.toUserId")
    @Mapping(target = "amount", source = "transfer.amount")
    @Mapping(target = "createdAt", source = "transfer.createdAt")
    @Mapping(target = "replayed", source = "replayed")
    TransferResponse toResponse(Transfer transfer, boolean replayed);
}
