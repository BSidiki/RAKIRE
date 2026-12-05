import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/errors/api_error.dart';
import '../domain/gift.dart';

/// Le catalogue des cadeaux, et leur envoi.
class GiftsApi {
  GiftsApi(this._client);

  final GraphQLClient _client;

  static const String _catalogue = '''
query Gifts(\$category: GiftCategory) { gifts(category: \$category) { ${Cadeau.fields} } }''';

  static const String _offrir = r'''
mutation SendGift($input: SendGiftInput!) { sendGift(input: $input) { id } }''';

  /// Le catalogue, du moins cher au plus cher. [categorie] `RAKIRE` pour les cadeaux de
  /// réconciliation seuls.
  Future<List<Cadeau>> catalogue({String? categorie}) async {
    final r = await _client.query(QueryOptions(
      document: gql(_catalogue),
      variables: {if (categorie != null) 'category': categorie},
      // Le catalogue change rarement : une lecture par session suffit.
      fetchPolicy: FetchPolicy.cacheFirst,
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    return (r.data!['gifts'] as List)
        .map((e) => Cadeau.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  /// Offre le cadeau : les pièces sont débitées, le créateur crédité, dans une seule
  /// opération côté serveur.
  Future<void> offrir(Cadeau cadeau, ContexteDuCadeau contexte, {int quantite = 1}) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_offrir),
      variables: {
        'input': {
          'receiverId': contexte.destinataireId,
          'giftId': cadeau.id,
          'quantity': quantite,
          if (contexte.videoId != null) 'videoId': contexte.videoId,
          if (contexte.liveId != null) 'liveId': contexte.liveId,
          if (contexte.duelId != null) 'duelId': contexte.duelId,
        },
      },
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }
}
