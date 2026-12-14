import { CardRow } from '../Schedule'

const storage = new LocalStorage()

@Entry(storage)
@Component
struct Today {
  @LocalStorageProp('loaded') loaded: boolean = false
  @LocalStorageProp('today') today: CardRow[] = []
  @LocalStorageProp('remaining') remaining: number = 0

  build() {
    Column() {
      Row() {
        Text($r('app.string.today')).fontSize(16).fontWeight(FontWeight.Bold).fontColor($r('app.color.text'))
        if (this.remaining > this.today.length) {
          Text(`+${this.remaining - this.today.length}`).fontSize(12).margin({ left: 8 }).fontColor($r('app.color.accent'))
        }
        Blank()
        Text($r('app.string.refresh')).fontSize(13).fontColor($r('app.color.accent'))
          .textAlign(TextAlign.Center).constraintSize({ minWidth: 48, minHeight: 48 }).padding({ left: 12, right: 12 })
          .border({ width: 1, color: $r('app.color.accent'), radius: 24 })
          .onClick(() => {
            postCardAction(this, { action: 'message', params: { update: true } })
          })
      }.width('100%')
      Column() {
        if (this.today.length === 0) {
          Text(this.loaded ? $r('app.string.free') : $r('app.string.connect'))
            .fontColor($r('app.color.secondary')).fontSize(15).maxLines(2)
        }
        ForEach(this.today, (item: CardRow) => {
          Row({ space: 8 }) {
            Text(item.time).fontSize(12).minFontSize(10).maxFontSize(12).maxLines(1)
              .constraintSize({ maxWidth: '45%' }).fontColor($r('app.color.accent'))
            Text(item.title).fontSize(14).maxLines(1).fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.text')).textOverflow({ overflow: TextOverflow.Ellipsis }).layoutWeight(2)
            Text(item.room).fontSize(12).maxLines(1).textAlign(TextAlign.End)
              .fontColor($r('app.color.secondary')).textOverflow({ overflow: TextOverflow.Ellipsis }).layoutWeight(1)
          }.width('100%').layoutWeight(1).padding({ left: 6, right: 6 }).borderRadius(8)
          .backgroundColor(item.live ? $r('app.color.highlight') : Color.Transparent)
        })
      }.layoutWeight(1).width('100%').justifyContent(FlexAlign.Center)
      .onClick(() => {
        postCardAction(this, { action: 'router', abilityName: 'EntryAbility', params: {} })
      })
    }.padding({ left: 14, right: 14, top: 6, bottom: 10 }).backgroundColor($r('app.color.surface'))
    .width('100%').height('100%')
  }
}
