import { CardRow } from '../Schedule'

const storage = new LocalStorage()

@Entry(storage)
@Component
struct Next {
  @LocalStorageProp('loaded') loaded: boolean = false
  @LocalStorageProp('next') next: CardRow = { title: '', room: '', time: '', day: '', live: false }

  build() {
    Column() {
      Row() {
        Text(this.next.live ? $r('app.string.live') : $r('app.string.next'))
          .fontColor($r('app.color.accent')).fontWeight(FontWeight.Medium).fontSize(13).maxLines(1).layoutWeight(1)
        Text(this.next.day).fontColor($r('app.color.secondary')).fontSize(12)
      }.width('100%')
      Blank()
      Text(this.next.title || (this.loaded ? $r('app.string.finished') : $r('app.string.connect')))
        .fontSize(18).minFontSize(14).maxFontSize(18).fontWeight(FontWeight.Bold).maxLines(2)
        .textOverflow({ overflow: TextOverflow.Ellipsis }).fontColor($r('app.color.text'))
      if (this.next.title) {
        Text(this.next.time).fontSize(14).minFontSize(10).maxFontSize(14).maxLines(1)
          .fontColor($r('app.color.accent')).margin({ top: 6 })
        Text(this.next.room).fontSize(13).maxLines(1).textOverflow({ overflow: TextOverflow.Ellipsis })
          .fontColor($r('app.color.secondary')).margin({ top: 2 })
      }
      Blank()
    }
    .alignItems(HorizontalAlign.Start).padding(14).width('100%').height('100%')
    .backgroundColor($r('app.color.surface'))
    .onClick(() => {
      postCardAction(this, { action: 'router', abilityName: 'EntryAbility', params: {} })
    })
  }
}
