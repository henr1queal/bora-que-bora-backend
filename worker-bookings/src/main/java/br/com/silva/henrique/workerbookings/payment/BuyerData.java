package br.com.silva.henrique.workerbookings.payment;

public record BuyerData(String name, String email, String cpfCnpj, String phone, String address,
                         String addressNumber, String postalCode, String province) {
}
