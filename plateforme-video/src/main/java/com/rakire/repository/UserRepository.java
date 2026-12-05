package com.rakire.repository;

import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    /**
     * Compteurs d'abonnés : incrément en SQL, jamais en lecture-modification-écriture.
     *
     * <p>Deux abonnements simultanés lus puis réécrits depuis l'application donneraient
     * +1 au lieu de +2. L'incrément est donc calculé par la base, qui sérialise les
     * écritures sur la ligne.
     *
     * <p>{@code clearAutomatically} est indispensable : un UPDATE en JPQL ne met pas à jour
     * les entités déjà chargées en session. Sans cela, la mutation renverrait au client le
     * compteur d'avant l'abonnement.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.followerCount = u.followerCount + :delta where u.id = :id")
    int addFollowerCount(@Param("id") UUID id, @Param("delta") int delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.followingCount = u.followingCount + :delta where u.id = :id")
    int addFollowingCount(@Param("id") UUID id, @Param("delta") int delta);

    /**
     * Abonnés de {@code userId}, du plus récent au plus ancien.
     *
     * <p>Pagination par clé (« keyset ») plutôt que par décalage : l'ordre reste juste
     * même si de nouveaux abonnements arrivent pendant la consultation, alors qu'un
     * OFFSET ferait réapparaître ou sauter des lignes.
     *
     * <p>Première page et page suivante séparées : un {@code :apresDate is null} laissait
     * PostgreSQL sans moyen de typer le paramètre, et la première page échouait (R29).
     */
    @Query("""
           select u from Follow f join User u on u.id = f.id.followerId
           where f.id.followeeId = :userId
           order by f.createdAt desc, u.id desc
           """)
    List<User> followersFirst(@Param("userId") UUID userId, Pageable page);

    /** Page suivante des abonnés. Voir {@link #followersFirst}. */
    @Query("""
           select u from Follow f join User u on u.id = f.id.followerId
           where f.id.followeeId = :userId
             and (f.createdAt < :apresDate
                  or (f.createdAt = :apresDate and u.id < :apresId))
           order by f.createdAt desc, u.id desc
           """)
    List<User> followersAfter(@Param("userId") UUID userId,
                              @Param("apresDate") Instant apresDate,
                              @Param("apresId") UUID apresId,
                              Pageable page);

    /** Abonnements de {@code userId}, du plus récent au plus ancien. Voir {@link #followersFirst}. */
    @Query("""
           select u from Follow f join User u on u.id = f.id.followeeId
           where f.id.followerId = :userId
           order by f.createdAt desc, u.id desc
           """)
    List<User> followingFirst(@Param("userId") UUID userId, Pageable page);

    /** Page suivante des abonnements. */
    @Query("""
           select u from Follow f join User u on u.id = f.id.followeeId
           where f.id.followerId = :userId
             and (f.createdAt < :apresDate
                  or (f.createdAt = :apresDate and u.id < :apresId))
           order by f.createdAt desc, u.id desc
           """)
    List<User> followingAfter(@Param("userId") UUID userId,
                              @Param("apresDate") Instant apresDate,
                              @Param("apresId") UUID apresId,
                              Pageable page);

    /**
     * Date du lien d'abonnement, nécessaire pour fabriquer le curseur de la page suivante.
     */
    @Query("""
           select f.createdAt from Follow f
           where f.id.followeeId = :followee and f.id.followerId = :follower
           """)
    Optional<Instant> findFollowDate(@Param("follower") UUID follower, @Param("followee") UUID followee);

    /**
     * Recherche par début de nom d'utilisateur ou de nom affiché, les comptes les plus
     * suivis en premier.
     *
     * <p>Recherche par préfixe et non « contient » : c'est ce qu'attend quelqu'un qui tape
     * un pseudo, et c'est ce qu'un index btree sait accélérer. Une recherche par
     * sous-chaîne imposerait une extension (pg_trgm) et un index bien plus lourd.
     *
     * <p>Le statut passe par un paramètre et non par un littéral : écrit en dur dans le
     * JPQL, Hibernate le rend en {@code 'ACTIVE'::UserStatus}, or le type PostgreSQL
     * s'appelle {@code user_status}. Lié en paramètre, la conversion déclarée sur l'entité
     * s'applique correctement.
     */
    @Query("""
           select u from User u
           where u.status = :statut
             and (u.username like :prefixe or lower(u.displayName) like :prefixe)
             and (:apresCompte is null
                  or u.followerCount < :apresCompte
                  or (u.followerCount = :apresCompte and u.id > :apresId))
           order by u.followerCount desc, u.id asc
           """)
    List<User> search(@Param("prefixe") String prefixe,
                      @Param("statut") UserStatus statut,
                      @Param("apresCompte") Integer apresCompte,
                      @Param("apresId") UUID apresId,
                      Pageable page);

    /** Recherche limitée aux comptes actifs : le seul usage côté API. */
    default List<User> searchActive(String prefixe, Integer apresCompte, UUID apresId, Pageable page) {
        return search(prefixe, UserStatus.ACTIVE, apresCompte, apresId, page);
    }
}
