package br.edu.utfpr.tcc.pessoa;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

record Pessoa(UUID id, String apelido, String nome, LocalDate nascimento, List<String> stack) {
}
