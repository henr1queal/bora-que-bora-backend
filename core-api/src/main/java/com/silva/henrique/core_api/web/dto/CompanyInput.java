package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.validation.ValidCnpj;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

public record CompanyInput(
        @NotBlank String name,
        @NotBlank(groups = OnCreate.class) @ValidCnpj(groups = OnCreate.class) String document,
        String contactEmail,
        String contactPhone,
        @Size(max = 1000) String about) {

    /**
     * CNPJ só é obrigatório/validado em cadastro NOVO — empresas já existentes com documento
     * nulo/CPF/formato livre continuam editando o resto do perfil sem serem travadas por isso
     * (decisão do dono do produto). Estende Default pra não perder as outras validações (@NotBlank
     * name, @Size about) quando usado explicitamente no endpoint de criação.
     */
    public interface OnCreate extends Default {
    }
}
