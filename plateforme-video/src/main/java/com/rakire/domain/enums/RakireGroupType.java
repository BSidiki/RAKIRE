package com.rakire.domain.enums;

/**
 * Nature d'un groupe du catalogue rakiré.
 *
 * <p>La parenté à plaisanterie ne lie pas que des ethnies : elle lie aussi des patronymes
 * et des localités. Les confondre appauvrirait le catalogue et rendrait certaines
 * alliances inexprimables.
 *
 * <p>Qualifie un <strong>groupe du catalogue</strong>, jamais une personne : aucun
 * utilisateur n'est rattaché à un groupe (règle 4.1).
 */
public enum RakireGroupType {
    ETHNIE, PATRONYME, LOCALITE
}
