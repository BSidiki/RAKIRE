/// Une page d'une liste paginée par curseur, comme les rend le serveur.
class Page<T> {
  const Page({required this.items, this.nextCursor, this.hasMore = false});

  final List<T> items;
  final String? nextCursor;
  final bool hasMore;
}
