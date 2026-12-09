package com.gestionesteticaintegral.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Current bank instructions for the single business location. */
@Entity
@Table(name = "bank_transfer_settings")
public class BankTransferSettings {
    @Id
    @Column(name = "id", length = 20)
    private String id = "MAIN";

    @Column(name = "bank_name", length = 120)
    private String bankName;
    @Column(name = "account_holder", length = 150)
    private String accountHolder;
    @Column(name = "account_type", length = 80)
    private String accountType;
    @Column(name = "account_number", length = 100)
    private String accountNumber;
    @Column(name = "currency", length = 20)
    private String currency;
    @Column(name = "instructions", length = 1000)
    private String instructions;

    protected BankTransferSettings() { }

    public static BankTransferSettings forMainLocation() { return new BankTransferSettings(); }

    public static BankTransferSettings forAccount(String id) {
        var account = new BankTransferSettings();
        account.id = id;
        return account;
    }

    public void update(String bankName, String accountHolder, String accountType,
            String accountNumber, String currency, String instructions) {
        this.bankName = required(bankName, 120);
        this.accountHolder = required(accountHolder, 150);
        this.accountType = required(accountType, 80);
        this.accountNumber = required(accountNumber, 100);
        this.currency = required(currency, 20);
        this.instructions = instructions == null ? "" : instructions.trim();
        if (this.instructions.length() > 1000)
            throw new IllegalArgumentException("Las instrucciones son demasiado largas");
    }

    private static String required(String value, int max) {
        if (value == null || value.isBlank() || value.trim().length() > max)
            throw new IllegalArgumentException("Faltan datos bancarios o superan el largo permitido");
        return value.trim();
    }

    public String getId() { return id; }
    public String getBankName() { return bankName; }
    public String getAccountHolder() { return accountHolder; }
    public String getAccountType() { return accountType; }
    public String getAccountNumber() { return accountNumber; }
    public String getCurrency() { return currency; }
    public String getInstructions() { return instructions; }
}
