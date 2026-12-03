package com.example.banking.api.mapper;

import com.example.banking.api.dto.EmailContactResponse;
import com.example.banking.api.dto.PhoneContactResponse;
import com.example.banking.api.dto.PublicUserResponse;
import com.example.banking.api.dto.UserProfileResponse;
import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = BankingMapperConfig.class)
public interface UserMapper {

    EmailContactResponse toEmail(EmailData data);

    PhoneContactResponse toPhone(PhoneData data);

    @Mapping(target = "id", source = "user.id")
    @Mapping(target = "name", source = "user.name")
    @Mapping(target = "dateOfBirth", source = "user.dateOfBirth")
    @Mapping(target = "emails", source = "emails")
    @Mapping(target = "phones", source = "phones")
    @Mapping(target = "balance", source = "account.balance")
    UserProfileResponse toProfile(User user, Account account,
                                  List<EmailData> emails, List<PhoneData> phones);

    @Mapping(target = "id", source = "user.id")
    @Mapping(target = "name", source = "user.name")
    @Mapping(target = "dateOfBirth", source = "user.dateOfBirth")
    @Mapping(target = "emails", source = "emails")
    @Mapping(target = "phones", source = "phones")
    PublicUserResponse toPublic(User user, List<EmailData> emails, List<PhoneData> phones);
}
